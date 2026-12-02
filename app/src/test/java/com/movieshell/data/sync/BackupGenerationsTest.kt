package com.movieshell.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class BackupGenerationsTest {
    private fun freshDir(): File = Files.createTempDirectory("backup-gen-test").toFile()

    @Test
    fun rotateKeepsThreeGenerations() {
        val dir = freshDir()
        // 写四轮：每轮先滚动再写最新，第四轮后最老的一代应被丢掉。
        repeat(4) { round ->
            BackupGenerations.rotate(dir)
            File(dir, BackupGenerations.LATEST_FILE_NAME).writeText("gen$round")
        }
        val gens = BackupGenerations.listGenerations(dir)
        assertEquals(3, gens.size)
        assertEquals("gen3", File(dir, BackupGenerations.LATEST_FILE_NAME).readText())
        assertEquals("gen2", File(dir, "backup_daily_1.json").readText())
        assertEquals("gen1", File(dir, "backup_daily_2.json").readText())
    }

    @Test
    fun rotateOnEmptyDirIsNoop() {
        val dir = freshDir()
        BackupGenerations.rotate(dir)
        assertTrue(BackupGenerations.listGenerations(dir).isEmpty())
    }

    @Test
    fun generationLabelMatchesIndex() {
        val dir = freshDir()
        assertEquals("最新", BackupGenerations.generationLabel(File(dir, "backup_daily.json")))
        assertEquals("第 1 代", BackupGenerations.generationLabel(File(dir, "backup_daily_1.json")))
        assertEquals("第 2 代", BackupGenerations.generationLabel(File(dir, "backup_daily_2.json")))
        assertEquals(-1, BackupGenerations.generationIndex(File(dir, "backup_daily_9.json")))
    }

    @Test
    fun listGenerationsSkipsMissingMiddle() {
        val dir = freshDir()
        File(dir, "backup_daily.json").writeText("new")
        File(dir, "backup_daily_2.json").writeText("old")
        val gens = BackupGenerations.listGenerations(dir)
        assertEquals(2, gens.size)
        assertEquals("backup_daily.json", gens[0].name)
        assertEquals("backup_daily_2.json", gens[1].name)
    }

    @Test
    fun commitNewGenerationRotatesThenPromotesTmp() {
        // v1.5.11 fix1（TA P2-2）：先滚旧代、再把临时文件改名成最新。
        val dir = freshDir()
        File(dir, "backup_daily.json").writeText("gen1")
        File(dir, "backup_daily_1.json").writeText("gen0")
        val tmp = File(dir, "backup_daily.new").apply { writeText("gen2") }
        assertTrue(BackupGenerations.commitNewGeneration(dir, tmp))
        assertTrue(!tmp.exists())
        assertEquals("gen2", File(dir, "backup_daily.json").readText())
        assertEquals("gen1", File(dir, "backup_daily_1.json").readText())
        assertEquals("gen0", File(dir, "backup_daily_2.json").readText())
    }

    @Test
    fun commitNewGenerationOnEmptyDirPromotesTmp() {
        val dir = freshDir()
        val tmp = File(dir, "backup_daily.new").apply { writeText("gen0") }
        assertTrue(BackupGenerations.commitNewGeneration(dir, tmp))
        assertEquals("gen0", File(dir, "backup_daily.json").readText())
        assertEquals(1, BackupGenerations.listGenerations(dir).size)
    }
}
