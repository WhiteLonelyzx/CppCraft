package com.cppcraft.studio.engine

/** Turns clang diagnostics into short Chinese explanations plus one-click fixes. */
object DiagnosticHelp {

    data class Fix(val kind: Kind, val line: Int, val column: Int, val replacement: String) {
        enum class Kind { INSERT_SEMICOLON, REPLACE_TOKEN }
    }

    data class Info(val summary: String, val hint: String, val fix: Fix?)

    private val didYouMean = Regex("""did you mean '([^']+)'""")
    private val missingInclude = Regex("""no member named '([^']+)' in namespace 'std'""")

    fun analyze(message: String, line: Int, column: Int): Info {
        val text = message.lowercase()
        didYouMean.find(message)?.let { match ->
            val suggestion = match.groupValues[1]
            return Info(
                summary = "拼写错误：可能是「" + suggestion + "」",
                hint = "clang 建议改为 " + suggestion + "，点击「修复」自动替换。",
                fix = Fix(Fix.Kind.REPLACE_TOKEN, line, column, suggestion),
            )
        }
        if (text.contains("expected ';'")) {
            return Info(
                summary = "缺少分号",
                hint = "这一行末尾可能少了分号；点击「修复」在行尾补上 ;",
                fix = Fix(Fix.Kind.INSERT_SEMICOLON, line, column, ";"),
            )
        }
        if (text.contains("undeclared identifier") || text.contains("was not declared in this scope")) {
            return Info(
                summary = "标识符未声明",
                hint = "检查拼写；若是标准库符号，确认已 #include 对应头文件；变量需先定义再使用。",
                fix = null,
            )
        }
        if (text.contains("no member named")) {
            return Info(
                summary = "类型没有这个成员",
                hint = "确认成员名拼写、对象类型，以及是否包含对应头文件。",
                fix = null,
            )
        }
        if (text.contains("expected expression") || text.contains("expected ')'")) {
            return Info(
                summary = "表达式/括号不完整",
                hint = "检查括号配对、运算符两侧是否有合法表达式。",
                fix = null,
            )
        }
        if (text.contains("invalid conversion") || text.contains("cannot convert")) {
            return Info(
                summary = "类型不匹配",
                hint = "检查赋值/传参的类型，必要时显式转换（static_cast<T>）。",
                fix = null,
            )
        }
        if (text.contains("too few arguments") || text.contains("too many arguments")) {
            return Info(
                summary = "函数参数数量不对",
                hint = "核对函数声明与调用处的参数个数和默认参数。",
                fix = null,
            )
        }
        if (text.contains("redefinition") || text.contains("multiple definition")) {
            return Info(
                summary = "重复定义",
                hint = "同一符号被定义多次；头文件里的函数/变量应加 inline 或改为声明。",
                fix = null,
            )
        }
        if (text.contains("unused variable") || text.contains("unused parameter")) {
            return Info(
                summary = "未使用的变量/参数",
                hint = "可以删除它，或加上 (void)变量; 表示有意保留。",
                fix = null,
            )
        }
        missingInclude.find(message)?.let { match ->
            return Info(
                summary = "标准库符号缺少头文件",
                hint = "尝试 #include 一个包含该成员的库头文件（例如 <string>、<vector>、<algorithm>）。",
                fix = null,
            )
        }
        return Info(summary = message, hint = "", fix = null)
    }
}
