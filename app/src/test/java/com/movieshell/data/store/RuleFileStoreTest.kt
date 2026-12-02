package com.movieshell.data.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class RuleFileStoreTest {
    @Test
    fun validateRuleRejectsEmptyAndWrongKind() {
        assertEquals("规则内容不能为空", RuleFileStore.validateRule("js", "   "))
        assertEquals("JS 规则里没找到 rule 声明，确认没删错", RuleFileStore.validateRule("js", "var x = 1;"))
        assertEquals("PY 规则里没找到 class Spider，确认没删错", RuleFileStore.validateRule("py", "def foo(): pass"))
        assertEquals("PHP 规则里没找到可执行内容，确认没删错", RuleFileStore.validateRule("php", "<?php // nothing"))
    }

    @Test
    fun validateRuleAcceptsRealShapes() {
        assertNull(RuleFileStore.validateRule("js", "var rule = { title: 'x' };"))
        assertNull(RuleFileStore.validateRule("js", "WeBox.define({ id: 'x' });"))
        assertNull(RuleFileStore.validateRule("py", "class Spider:\n    pass"))
        assertNull(RuleFileStore.validateRule("php", "<?php function play() {}"))
    }

    @Test
    fun writeRuleTextBacksUpPreviousVersion() {
        val dir = Files.createTempDirectory("rule-edit-test").toFile()
        val file = File(dir, "test.js")
        file.writeText("var rule = { title: 'v1' };")
        assertTrue(RuleFileStore.writeRuleText(file, "var rule = { title: 'v2' };"))
        assertEquals("var rule = { title: 'v2' };", file.readText())
        val bak = RuleFileStore.ruleBackupFile(file)
        assertTrue(bak.isFile)
        assertEquals("var rule = { title: 'v1' };", RuleFileStore.readRuleText(bak))
        assertTrue(RuleFileStore.hasRuleBackup(file))
    }

    @Test
    fun readRuleTextRejectsOversize() {
        val dir = Files.createTempDirectory("rule-edit-test").toFile()
        val file = File(dir, "big.js")
        file.writeBytes(ByteArray(RuleFileStore.MAX_RULE_TEXT_BYTES + 1))
        assertNull(RuleFileStore.readRuleText(file))
    }
}
