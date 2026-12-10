package com.rvdjv.pawnmc.apps_data.data_update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * The release build settings the update pipeline depends on.
 *
 * `Upload R8 mapping file` in CI reported "No files were found with the provided path:
 * app/build/outputs/mapping/newer/release/mapping.txt". Two wrong assumptions were behind
 * it, and both are pinned here so neither can come back:
 *
 *  1. that a `mappingFileUploadEnabled` switch had to be turned on - it does not exist on
 *     the AGP 8 `BuildType` DSL at all (it is an unresolved reference), R8 writes the file
 *     whenever minification is enabled;
 *  2. that the file lands in `<flavor>/<buildType>/` - AGP 8 writes it under the *variant*
 *     name, i.e. `mapping/newerRelease/mapping.txt`.
 */
class ReleaseMappingConfigTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `the release build type enables R8 so a mapping is produced`() {
        val releaseBlock = releaseBlockOf(appBuildScript())

        assertTrue(
            "the release block must exist in app/build.gradle.kts",
            releaseBlock.isNotBlank()
        )
        assertTrue(
            "release build must enable R8 (`isMinifyEnabled = true`); it is the only thing " +
                "needed for R8 to write mapping.txt",
            releaseBlock.contains("isMinifyEnabled = true")
        )
        assertFalse(
            "`mappingFileUploadEnabled` does not exist in the AGP 8 DSL; assigning it makes " +
                "the build script fail with `Unresolved reference`. Nothing has to be set " +
                "beyond `isMinifyEnabled = true`.",
            appBuildScript().contains("mappingFileUploadEnabled")
        )
    }

    @Test
    fun `the CI workflow archives the mapping at the per-variant path AGP writes`() {
        val workflow = workflowFile("ci.yml")

        assertTrue(
            "AGP 8 writes mapping.txt under `mapping/<flavor>Release/`; CI must upload that " +
                "exact path, otherwise every release archives no mapping at all",
            workflow.contains(
                "app/build/outputs/mapping/\${{ matrix.flavor }}Release/mapping.txt"
            )
        )
        assertTrue(
            "a mapping is only written when the build ran and R8 succeeded; the upload must not " +
                "run after a failed build and fail a second time on the missing file",
            workflow.contains("name: Upload R8 mapping file\n        if: success()") &&
                workflow.contains("if-no-files-found: warn")
        )
    }

    @Test
    fun `the mapping archive name matches the artifact of the same flavor`() {
        val workflow = workflowFile("ci.yml")
        val apkArtifact = "app-\${{ matrix.label }}-release"
        val mappingArtifact = "mapping-\${{ matrix.label }}-release"

        assertTrue(
            "the APK and its mapping must be archived under matching labels so a crash can " +
                "be traced to the exact build",
            workflow.contains(apkArtifact) && workflow.contains(mappingArtifact)
        )
    }

    @Test
    fun `the CI workflow no longer hides a failed flavor behind always upload steps`() {
        val workflow = workflowFile("ci.yml")

        assertTrue(
            "the APK upload must run only after the build succeeded; `if: always()` archived a " +
                "stale or missing APK and still reported the leg as green",
            !workflow.contains("Upload Release APK\n        if: always()") &&
                workflow.contains("if-no-files-found: error")
        )
        assertTrue(
            "each flavor leg must clean its own build directory, otherwise a restored or reused " +
                "`app/build` can serve the other flavor's APK",
            workflow.contains("rm -rf app/build")
        )
        assertTrue(
            "concurrency must be per flavor: a shared ref group cancels the other matrix leg",
            workflow.contains("ci-\${{ github.ref }}-build-\${{ matrix.flavor }}")
        )
        assertFalse(
            "`matrix.*` is not defined at workflow level, so a workflow-level concurrency " +
                "group resolves to an empty suffix and cancels every run on the branch; the " +
                "key belongs on the job",
            workflow.startsWith("name: CI Build") &&
                Regex("(?m)^concurrency:").containsMatchIn(workflow.split("\njobs:").first())
        )
    }

    private fun appBuildScript(): String {
        val script = File(repositoryRoot(), "app/build.gradle.kts")
        assertTrue("expected ${script.absolutePath} to exist", script.isFile)
        return script.readText()
    }

    private fun workflowFile(name: String): String {
        val file = File(repositoryRoot(), ".github/workflows/$name")
        assertTrue("expected ${file.absolutePath} to exist", file.isFile)
        return file.readText()
    }

    /**
     * The text of `release { ... }` inside `buildTypes`, brace-matched.
     *
     * A plain `contains` on the whole file would also match a mention in a comment, which is
     * precisely the failure this test has to catch.
     */
    private fun releaseBlockOf(script: String): String {
        val buildTypes = script.indexOf("buildTypes {")
        if (buildTypes < 0) return ""
        val release = script.indexOf("release {", buildTypes)
        if (release < 0) return ""
        var depth = 0
        var index = script.indexOf('{', release)
        val start = index
        while (index < script.length) {
            when (script[index]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return script.substring(start, index + 1)
                }
            }
            index++
        }
        return script.substring(start)
    }

    /** Walks up from the test working directory until the repository root is found. */
    private fun repositoryRoot(): File {
        var dir: File? = File(System.getProperty("user.dir").orEmpty()).absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile && File(dir, "app").isDirectory) return dir
            dir = dir.parentFile
        }
        error("Could not locate the PawnMC repository root from ${System.getProperty("user.dir")}")
    }
}
