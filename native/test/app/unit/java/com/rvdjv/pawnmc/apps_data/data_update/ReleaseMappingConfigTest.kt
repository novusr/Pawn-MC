package com.rvdjv.pawnmc.apps_data.data_update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * The release build settings the update pipeline depends on.
 *
 * `Upload R8 mapping file` in CI reported "No files were found with the provided path:
 * app/build/outputs/mapping/newer/release/mapping.txt". The file was not missing because
 * of a workflow bug: R8 only writes it when `mappingFileUploadEnabled` is on for the build
 * type, and the release build did not set it. A release APK without a mapping file cannot
 * de-obfuscate crash reports, so the setting is now pinned by a test that reads the real
 * Gradle script instead of trusting a comment.
 *
 * This runs as a JVM unit test, i.e. exactly in the CI job that also builds the APK, which
 * means the check cannot drift away from the build it describes.
 */
class ReleaseMappingConfigTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `the release build type enables the R8 mapping file`() {
        val buildScript = appBuildScript()
        val releaseBlock = releaseBlockOf(buildScript)

        assertTrue(
            "the release block must exist in app/build.gradle.kts",
            releaseBlock.isNotBlank()
        )
        assertTrue(
            "release build must enable R8 (`isMinifyEnabled = true`); otherwise the " +
                "mapping file and `mappingFileUploadEnabled` are meaningless",
            releaseBlock.contains("isMinifyEnabled = true")
        )
        assertTrue(
            "`mappingFileUploadEnabled = true` must be set on the release build type, " +
                "otherwise R8 never writes app/build/outputs/mapping/<flavor>/release/mapping.txt",
            releaseBlock.contains("mappingFileUploadEnabled = true")
        )
    }

    @Test
    fun `the CI workflow archives the mapping at the path the build type writes`() {
        val workflow = workflowFile("ci.yml")
        val mappingPath = "app/build/outputs/mapping/\${{ matrix.flavor }}/release/mapping.txt"

        assertTrue(
            "CI must upload the mapping that the release build type writes",
            workflow.contains(mappingPath)
        )
        assertTrue(
            "a missing mapping used to be a warning; it must fail the build now",
            workflow.contains("name: Upload R8 mapping file") &&
                workflow.contains("if-no-files-found: error")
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

    private fun appBuildScript(): String {
        val root = repositoryRoot()
        val script = File(root, "app/build.gradle.kts")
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
     * A plain `contains` on the whole file would also match `mappingFileUploadEnabled` in
     * a comment, which is precisely the failure this test has to catch.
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
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile && File(dir, "app").isDirectory) return dir
            dir = dir.parentFile
        }
        error("Could not locate the PawnMC repository root from ${System.getProperty("user.dir")}")
    }
}
