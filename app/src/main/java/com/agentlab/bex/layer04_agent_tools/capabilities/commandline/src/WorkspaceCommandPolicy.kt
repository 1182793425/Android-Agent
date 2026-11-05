package com.agentlab.bex.layer04_agent_tools.capabilities.commandline.src

import java.io.File

/** 有限文件命令编译器：先校验所有参数，再构造 Shell，不执行任意脚本。 */
object WorkspaceCommandPolicy {
    private data class Token(val text: String, val operator: Boolean = false)
    private val options = mapOf(
        "pwd" to emptySet(), "echo" to setOf("-n"), "printf" to emptySet(),
        "ls" to setOf("-a", "-l", "-la", "-al", "-h"), "cat" to setOf("-n"),
        "mkdir" to setOf("-p"), "touch" to emptySet(), "rm" to setOf("-r", "-f", "-rf", "-fr"),
        "cp" to emptySet(), "mv" to emptySet(), "wc" to setOf("-l", "-w", "-c"),
    )
    fun compile(command: String, root: File, directory: File): String {
        val tokens = tokenize(command)
        require(tokens.isNotEmpty())
        val groups = mutableListOf<MutableList<Token>>(mutableListOf())
        tokens.forEach { token ->
            if (token.operator && token.text == "&&") groups.add(mutableListOf()) else groups.last().add(token)
        }
        return groups.joinToString(" && ") { group ->
            require(group.isNotEmpty() && !group.first().operator)
            val name = group.first().text
            val allowed = options[name] ?: throw SecurityException("WORKSPACE_COMMAND_UNSUPPORTED")
            val redirect = group.indexOfFirst { it.operator }
            val args = if (redirect < 0) group.drop(1) else group.subList(1, redirect)
            require(args.none { it.operator })
            val output = if (redirect >= 0) {
                require(group[redirect].text in setOf(">", ">>") && redirect == group.size - 2 && !group.last().operator)
                group[redirect].text + " " + quote(resolve(group.last().text, root, directory, false).path)
            } else ""
            val operands = mutableListOf<String>()
            val rendered = args.map { token ->
                val value = token.text
                if (name in setOf("echo", "printf")) quote(value)
                else if (value.startsWith("-")) {
                    require(value in allowed) { "不支持此选项" }; quote(value)
                } else {
                    operands.add(value)
                    quote(resolve(value, root, directory, name in setOf("ls", "cat", "wc")).path)
                }
            }
            when (name) {
                "pwd" -> require(args.isEmpty())
                "cp", "mv" -> require(operands.size == 2 && resolve(operands[0], root, directory, false).isFile && !resolve(operands[1], root, directory, false).isDirectory)
                "mkdir", "touch", "rm", "cat", "wc" -> require(operands.isNotEmpty())
                "printf" -> require(args.isNotEmpty())
            }
            (listOf(quote("/system/bin/" + name)) + rendered + output).filter { it.isNotEmpty() }.joinToString(" ")
        }
    }
    fun resolve(path: String, root: File, directory: File, allowRoot: Boolean = true): File {
        val raw = File(path).let { if (it.isAbsolute) it else File(directory, path) }.absoluteFile.toPath().normalize().toFile()
        val canonical = raw.canonicalFile
        // 拒绝符号链接路径，不允许访问其他会话和应用配置。
        if (raw.path != canonical.path || !(canonical.path.startsWith(root.path + File.separator) || allowRoot && canonical == root))
            throw SecurityException("WORKSPACE_ACCESS_DENIED")
        return canonical
    }
    private fun quote(value: String) = "'" + value.replace("'", "'\\''") + "'"
    private fun tokenize(source: String): List<Token> {
        val result = mutableListOf<Token>()
        val value = StringBuilder()
        var quote: Char? = null
        var started = false
        var i = 0
        fun flush() { if (started) { result.add(Token(value.toString())); value.setLength(0); started = false } }
        while (i < source.length) {
            val c = source[i++]
            if (quote != null) {
                if (c == quote) quote = null else value.append(c)
            } else when {
                c == '\'' || c == '"' -> { quote = c; started = true }
                c.isWhitespace() -> flush()
                c == '>' -> { flush(); val append = i < source.length && source[i] == '>'; if (append) i++; result.add(Token(if (append) ">>" else ">", true)) }
                c == '&' && i < source.length && source[i] == '&' -> { i++; flush(); result.add(Token("&&", true)) }
                c in "|;&<`$\\(){}" -> throw SecurityException("WORKSPACE_SYNTAX_UNSUPPORTED")
                else -> { value.append(c); started = true }
            }
        }
        require(quote == null)
        flush()
        return result
    }
}
