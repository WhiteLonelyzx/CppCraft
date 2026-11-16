package com.cppcraft.studio.editor

enum class CompletionKind { Keyword, Type, Std, Project, Member, Semantic }

data class CompletionItem(
    val label: String,
    val kind: CompletionKind,
    val detail: String = "",
)

/**
 * Lightweight, offline code completion.
 *
 * Dev-C++ itself ships a parser-based completion; on Android a conservative
 * word/prefix engine over the project plus curated C++ vocabulary gives most of
 * the benefit with none of the startup cost of clangd.
 */
object CompletionEngine {

    private val keywords = listOf(
        "alignas", "alignof", "auto", "break", "case", "catch", "class", "concept", "const",
        "consteval", "constexpr", "constinit", "const_cast", "continue", "co_await", "co_return",
        "co_yield", "decltype", "default", "delete", "do", "dynamic_cast", "else", "enum",
        "explicit", "export", "extern", "false", "for", "friend", "goto", "if", "inline",
        "mutable", "namespace", "new", "noexcept", "nullptr", "operator", "private", "protected",
        "public", "register", "reinterpret_cast", "requires", "return", "sizeof", "static",
        "static_assert", "static_cast", "struct", "switch", "template", "this", "thread_local",
        "throw", "true", "try", "typedef", "typeid", "typename", "union", "using", "virtual",
        "volatile", "while", "override", "final",
    )

    private val types = listOf(
        "bool", "char", "char8_t", "char16_t", "char32_t", "double", "float", "int", "long",
        "short", "signed", "unsigned", "void", "wchar_t", "size_t", "ssize_t", "int8_t",
        "int16_t", "int32_t", "int64_t", "uint8_t", "uint16_t", "uint32_t", "uint64_t",
        "intptr_t", "uintptr_t", "ptrdiff_t", "std::string", "std::vector", "std::map",
        "std::set", "std::unordered_map", "std::unordered_set", "std::pair", "std::tuple",
        "std::array", "std::deque", "std::list", "std::queue", "std::stack",
        "std::shared_ptr", "std::unique_ptr", "std::weak_ptr", "std::optional", "std::variant",
        "std::function", "std::thread", "std::mutex", "std::ifstream", "std::ofstream",
        "std::stringstream", "std::fstream",
    )

    private val stdWords = listOf(
        "std::cout", "std::cin", "std::cerr", "std::endl", "std::getline", "std::make_pair",
        "std::make_shared", "std::make_unique", "std::move", "std::swap", "std::sort",
        "std::find", "std::find_if", "std::reverse", "std::accumulate", "std::max", "std::min",
        "std::abs", "std::sqrt", "std::pow", "std::floor", "std::ceil", "std::round",
        "std::to_string", "std::stoi", "std::stod", "std::string_view", "std::stringstream",
        "std::numeric_limits", "std::is_same", "std::enable_if", "std::forward",
        "std::runtime_error", "std::out_of_range", "std::invalid_argument", "std::exception",
        "std::begin", "std::end", "std::size", "std::data", "std::fill", "std::copy",
        "std::transform", "std::for_each", "std::count", "std::count_if", "std::any_of",
        "std::all_of", "std::none_of", "std::lower_bound", "std::upper_bound", "std::unique",
        "std::erase", "std::erase_if", "std::emplace_back", "std::printf", "std::scanf",
    )

    private val members = listOf(
        "size", "empty", "clear", "begin", "end", "cbegin", "cend", "front", "back", "data",
        "push_back", "pop_back", "emplace_back", "emplace", "insert", "erase", "at", "find",
        "count", "resize", "reserve", "capacity", "shrink_to_fit", "assign", "append",
        "substr", "c_str", "length", "compare", "replace", "first", "second", "get", "reset",
        "swap", "merge", "key", "value", "has_value", "value_or", "lock", "unlock", "join",
        "detach", "open", "close", "read", "write", "seekg", "seekp", "tellg", "tellp",
        "good", "fail", "eof", "precision", "width", "fill", "setf", "unsetf",
    )

    private val snippetHints = listOf(
        "for (int i = 0; i < n; ++i) {" to "for 循环",
        "for (const auto &item : items) {" to "范围 for",
        "while (condition) {" to "while 循环",
        "if (condition) {" to "if 语句",
        "std::cout << value << std::endl;" to "输出一行",
        "std::vector<int> values;" to "vector 定义",
        "class MyClass {" to "类定义",
        "int main(int argc, char **argv) {" to "主函数带参数",
    )

    private val candidateCache = HashMap<String, List<CompletionItem>>()

    /** Tokens harvested from the project's sources (identifiers of 3+ chars). */
    fun projectItems(words: Collection<String>): List<CompletionItem> =
        words.map { CompletionItem(it, CompletionKind.Project, "工程") }

    private fun vocabulary(): List<CompletionItem> {
        candidateCache["vocab"]?.let { return it }
        val items = ArrayList<CompletionItem>()
        stdWords.forEach { items += CompletionItem(it, CompletionKind.Std, "std") }
        types.forEach { items += CompletionItem(it, CompletionKind.Type, "类型") }
        keywords.forEach { items += CompletionItem(it, CompletionKind.Keyword, "关键字") }
        candidateCache["vocab"] = items
        return items
    }

    fun memberItems(): List<CompletionItem> =
        members.map { CompletionItem(it, CompletionKind.Member, "成员") }

    fun snippetItems(): List<CompletionItem> =
        snippetHints.map { CompletionItem(it.first, CompletionKind.Keyword, it.second) }

    /**
     * @param prefix  word characters immediately left of the caret
     * @param afterDot true when the caret directly follows '.' or '->'
     */
    fun suggest(prefix: String, afterDot: Boolean, projectWords: Collection<String>, limit: Int = 8): List<CompletionItem> {
        if (afterDot) {
            val memberCandidates = if (prefix.isEmpty()) memberItems()
            else memberItems().filter { it.label.startsWith(prefix, ignoreCase = true) }
            return memberCandidates.take(limit)
        }
        if (prefix.length < 2) return emptyList()
        val lower = prefix.lowercase()
        val local = projectWords.asSequence()
            .filter { it.length > 2 && it.startsWith(prefix, ignoreCase = true) }
            .map { CompletionItem(it, CompletionKind.Project, "工程") }
        val vocab = vocabulary().asSequence().filter {
            it.label.startsWith(prefix, ignoreCase = true) ||
                it.label.removePrefix("std::").startsWith(prefix, ignoreCase = true)
        }
        val snips = snippetHints.asSequence()
            .filter { it.first.startsWith(prefix, ignoreCase = true) }
            .map { CompletionItem(it.first, CompletionKind.Keyword, it.second) }
        val merged = ArrayList<CompletionItem>()
        val seen = HashSet<String>()
        for (item in local + snips + vocab) {
            val key = item.label.lowercase()
            if (!seen.add(key)) continue
            merged += item
            if (merged.size >= limit) break
        }
        // Prefer shorter labels when everything else ties.
        return merged.sortedBy { it.label.length }
    }
}
