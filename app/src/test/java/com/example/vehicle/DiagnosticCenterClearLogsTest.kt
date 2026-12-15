package com.example.vehicle

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DiagnosticCenterClearLogsTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun clearLogsReportsSuccessWhenAllRotatedFilesAreRemoved() {
        val directory = temporaryFolder.newFolder("normal")
        val center = DiagnosticCenter()
        center.attachLogDirectory(directory)
        center.log("Test", "INFO", "diagnostic entry")
        val logFile = File(directory, "diag_log_0.txt")
        assertTrue(logFile.isFile)

        assertTrue(center.clearLogs())
        assertFalse(logFile.exists())
    }

    @Test
    fun clearLogsReportsFailureWhenAFileCannotBeDeleted() {
        val directory = temporaryFolder.newFolder("blocked")
        val blockingPath = File(directory, "diag_log_0.txt")
        assertTrue(blockingPath.mkdir())
        File(blockingPath, "child.txt").writeText("keep directory non-empty")

        val center = DiagnosticCenter()
        center.attachLogDirectory(directory)

        assertFalse(center.clearLogs())
        assertTrue(blockingPath.exists())
        assertTrue(File(blockingPath, "child.txt").isFile)
    }
}
