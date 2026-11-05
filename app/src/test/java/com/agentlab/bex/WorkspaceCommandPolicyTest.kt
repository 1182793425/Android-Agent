package com.agentlab.bex

import com.agentlab.bex.layer04_agent_tools.capabilities.commandline.src.WorkspaceCommandPolicy
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WorkspaceCommandPolicyTest {
    @get:Rule val temporary = TemporaryFolder()
    private fun denied(block: () -> Unit) {
        try { block(); fail("应拒绝越界或不支持的命令") } catch (_: IllegalArgumentException) {} catch (_: SecurityException) {}
    }
    @Test fun confinesPathsAndRejectsShellEscape() {
        val root = temporary.newFolder("session-a").canonicalFile
        val sibling = temporary.newFolder("session-b").canonicalFile
        val commands = listOf("touch ../settings", "echo test > ../secret", "rm -rf .",
            "sh -c 'touch x'", "echo x; touch y", "touch \$(pwd)",
            "ln -s ../settings link", "cp -r . copy", "touch '${File(sibling, "file").path}'")
        commands.forEach { command -> denied { WorkspaceCommandPolicy.compile(command, root, root) } }
        assertFalse(File(sibling, "file").exists())
    }
    @Test fun compilesQuotedFileContentWithoutExpansion() {
        val root = temporary.newFolder().canonicalFile
        val script = WorkspaceCommandPolicy.compile("mkdir -p docs && printf '%s' 'hello \$(id)' > 'docs/a b.txt'", root, root)
        assertTrue(script.contains("'/system/bin/printf'"))
        assertTrue(script.contains("'hello \$(id)'"))
        assertTrue(script.contains(File(root, "docs/a b.txt").path))
    }
    @Test fun refusesCopyThroughImplicitDirectoryTarget() {
        val root = temporary.newFolder().canonicalFile
        File(root, "source").writeText("data")
        File(root, "target").mkdir()
        denied { WorkspaceCommandPolicy.compile("cp source target", root, root) }
        assertTrue(WorkspaceCommandPolicy.compile("cp source result", root, root).contains("result"))
    }
    @Test fun rejectsSymlinksWhenPlatformSupportsThem() {
        val root = temporary.newFolder().canonicalFile
        val outside = temporary.newFile()
        val link = File(root, "link").toPath()
        try { java.nio.file.Files.createSymbolicLink(link, outside.toPath()) }
        catch (_: Exception) { org.junit.Assume.assumeTrue("宿主不支持创建符号链接", false) }
        denied { WorkspaceCommandPolicy.compile("echo x > link", root, root) }
    }
}
