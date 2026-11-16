package com.cppcraft.studio.engine

/**
 * Pinned list of Termux packages bundled with the IDE: Clang/LLD/libc++, the LLDB
 * debugger, clangd (LSP) and git. SHA-256 values come from the Termux APT index.
 */
object ToolchainManifest {
    const val CLANG_VERSION = "21.1.8"
    const val LLDB_VERSION = "21.1.8"
    const val CLANG_RESOURCE_DIR = "21"
    const val TARGET_API = 24

    data class Pkg(val name: String, val path: String, val size: Long, val sha256: String)

    val mirrors = listOf(
        "https://mirrors.tuna.tsinghua.edu.cn/termux/apt/termux-main/",
        "https://mirrors.ustc.edu.cn/termux/apt/termux-main/",
        "https://mirrors.bfsu.edu.cn/termux/apt/termux-main/",
        "https://packages.termux.dev/apt/termux-main/",
    )

    val aarch64: List<Pkg> = listOf(
        Pkg("clang", "pool/main/c/clang/clang_21.1.8-3_aarch64.deb", 30740228L, "9fb565013b96ce10abd8f8f217aaebb48f72873f53acbf8886329bcea841a21c"),
        Pkg("libandroid-glob", "pool/main/liba/libandroid-glob/libandroid-glob_0.6-3_aarch64.deb", 7032L, "2276ae8adedf0db76c2f4ffc94cc4cceb2f4f5d78e021b54e2e046d1233e7826"),
        Pkg("libc++", "pool/main/libc/libc++/libc++_30_aarch64.deb", 341604L, "53d0b84a7ba7459024257cb94d5b136fe13ef858567f65a8064b35950799f2ca"),
        Pkg("libcompiler-rt", "pool/main/libc/libcompiler-rt/libcompiler-rt_21.1.8-3_aarch64.deb", 3024604L, "89de02f642e34fa6494ad16105bd08510bd1dbdbe4fdb2b297aaa4f4e8e534b6"),
        Pkg("libffi", "pool/main/libf/libffi/libffi_3.8.0_aarch64.deb", 37592L, "4f255badf74cd31f6a2801c17fa1444199c84c834b517b7c843e2fe9ebe91d77"),
        Pkg("libiconv", "pool/main/libi/libiconv/libiconv_1.19_aarch64.deb", 562724L, "fe9481b1dc101c6c3552943f25435109fd522aecc615ae49594f9fbee863bb37"),
        Pkg("libllvm", "pool/main/libl/libllvm/libllvm_21.1.8-3_aarch64.deb", 30733892L, "5056a73f2645fc9c0759e6f94a1bd6edcf36305acaef58dc685211ced9cc2a02"),
        Pkg("liblzma", "pool/main/libl/liblzma/liblzma_5.8.4_aarch64.deb", 194796L, "44e95e6e60dddb3705e60a344a4f009a1085a210797342b721eaff41b44033c0"),
        Pkg("libxml2", "pool/main/libx/libxml2/libxml2_2.15.4-1_aarch64.deb", 442652L, "d315861bbcf716cfb088f53cddab9fb6a96430cc66769f79774cc69c2f53bcff"),
        Pkg("lld", "pool/main/l/lld/lld_21.1.8-3_aarch64.deb", 2812212L, "6299c8fdff59dcff972f6b444805bcdb211c2bd797a64d2ddb3875e699f30630"),
        Pkg("llvm", "pool/main/l/llvm/llvm_21.1.8-3_aarch64.deb", 14911960L, "2d17e4dde485cae71e6872d19ce1d44555789208708b4e0fd15ebf6818a146d3"),
        Pkg("ncurses", "pool/main/n/ncurses/ncurses_6.6.20260307+really6.5.20250830_aarch64.deb", 557792L, "f44bbfdc3d42ec0217bffa978309390e59cea5a48a9a83226d4a496c42ad0b99"),
        Pkg("ndk-sysroot", "pool/main/n/ndk-sysroot/ndk-sysroot_30_aarch64.deb", 1996888L, "73502f9b04fce210c430c83bf9ae2b8e332ba5c319f3eb94a61ba5cef090f787"),
        Pkg("zlib", "pool/main/z/zlib/zlib_1.3.2_aarch64.deb", 62840L, "75e7d0af17fcc3b40004309fdc00a1ddb9ae08346dce5e269902c34ac3966ac9"),
        Pkg("zstd", "pool/main/z/zstd/zstd_1.5.7-1_aarch64.deb", 360488L, "e1b4a5113648da8de189620ba1fce74c48b2d0833d9043391b9a1c91fb606fd3"),
        Pkg("lldb", "pool/main/l/lldb/lldb_21.1.8-3_aarch64.deb", 5493496L, "705b1a59918a2aedab0177ee0c8d51a1155faea681cb8a513b0ce25e406f574b"),
        Pkg("libandroid-spawn", "pool/main/liba/libandroid-spawn/libandroid-spawn_0.3_aarch64.deb", 15216L, "7988fa788ef48ab5da9660443905a2e4099ac36221739d72f5c39acc644b4d1c"),
        Pkg("libedit", "pool/main/libe/libedit/libedit_20260512-3.1-0_aarch64.deb", 79888L, "728da8f45e9c0027f0c5844346dd8cea153a43394bceee36a257972acf0ed440"),
        Pkg("python", "pool/main/p/python/python_3.14.8_aarch64.deb", 4852092L, "55fcd7c23a603ba0caeca3ef9e670ec88ff71c1a480101de4983629792563b5e"),
        Pkg("ncurses-ui-libs", "pool/main/n/ncurses-ui-libs/ncurses-ui-libs_6.6.20260307+really6.5.20250830_aarch64.deb", 32940L, "7393f369009be189b3d4ec1f9b16ebd57621d6a1b22949ae07685573950d1f37"),
        Pkg("readline", "pool/main/r/readline/readline_8.3.6_aarch64.deb", 294164L, "616cc73009bc0223f61caed8dd09455714455aa5ea5e180126e2f69c4c775136"),
        Pkg("libsqlite", "pool/main/libs/libsqlite/libsqlite_3.54.1_aarch64.deb", 768964L, "0856cac8cc87f6e112f2eef4fcac6ad5cb08209ecb7cc260f997874fc186a3c0"),
        Pkg("openssl", "pool/main/o/openssl/openssl_1:3.6.5_aarch64.deb", 2482764L, "a2fb7856875e63ef6b90442752e05974813372c3ca86d2513a78ea43c67a0f8b"),
        Pkg("libbz2", "pool/main/libb/libbz2/libbz2_1.0.8-8_aarch64.deb", 26116L, "4335d7f060650b0aabef545d1334c2f9f280223d5962e13c24a00ec934b794ba"),
        Pkg("libexpat", "pool/main/libe/libexpat/libexpat_2.9.0_aarch64.deb", 100256L, "f8a104e8227c9c181f6818658a3ee2fa4c107fac94219b068144fc6591086cdb"),
        Pkg("libcrypt", "pool/main/libc/libcrypt/libcrypt_0.2-6_aarch64.deb", 8880L, "6c283eed576b98cc3568f99638156f8588f77d979579d03bef8683d6eb8601e1"),
        Pkg("gdbm", "pool/main/g/gdbm/gdbm_1.26-1_aarch64.deb", 150284L, "c378de833aae3cf41f3028491ea11836479d9833ab653edc27d0c0e0e691d5c5"),
        Pkg("libandroid-support", "pool/main/liba/libandroid-support/libandroid-support_29-1_aarch64.deb", 10880L, "f2f145d6135ad4843ac9670153be3e3944dc1e6f1736d46d2306c28f2b86f517"),
        Pkg("libandroid-posix-semaphore", "pool/main/liba/libandroid-posix-semaphore/libandroid-posix-semaphore_0.1-4_aarch64.deb", 4076L, "0efa8677a0166315ba4e685863712eba0ca0a1732827492f38226e2723730c7a"),
        Pkg("ca-certificates", "pool/main/c/ca-certificates/ca-certificates_1:2026.10.20-1_all.deb", 110132L, "ab8a7fe63293b455c02399ee125eb8a0041e430ccfdf89a5be8317522fdf9107"),
        Pkg("git", "pool/main/g/git/git_2.56.0_aarch64.deb", 4541040L, "dcdd22c5fdf7bdb5b825a03a17441d43858ed8515fea57fbb37eb42e733ca82f"),
        Pkg("less", "pool/main/l/less/less_710_aarch64.deb", 143624L, "bff261b48553bcde3a93e0d7c2a51dbb1b7e5025767a1ee9a1cb4459a3789499"),
        Pkg("libcurl", "pool/main/libc/libcurl/libcurl_8.23.0_aarch64.deb", 1043340L, "2011bb9709261bb3d5ecaa6672faa333be14cf48ad4af37031e3e365309557ac"),
        Pkg("libnghttp2", "pool/main/libn/libnghttp2/libnghttp2_1.70.0_aarch64.deb", 95924L, "ab2e0a3408fe4934ffdf774bd5049a265db2e6db62dcb651baecbecfb81e3f0b"),
        Pkg("libnghttp3", "pool/main/libn/libnghttp3/libnghttp3_1.18.0_aarch64.deb", 69668L, "0be2ee96def3608afaf24eb0b4b55f3484a37c95ea21bb1d6d85c7d543467603"),
        Pkg("libngtcp2", "pool/main/libn/libngtcp2/libngtcp2_1.25.0_aarch64.deb", 174068L, "f471bad7f4329b6b0b4aedf124e0a23a35f6ac99bfbae73304136f8bfd570fc3"),
        Pkg("libssh2", "pool/main/libs/libssh2/libssh2_1.11.1-2_aarch64.deb", 219220L, "1add4e0a926b848814e7e2f1817ea28b123c54cabd5bbc4e5cfd65291cbad84e"),
        Pkg("pcre2", "pool/main/p/pcre2/pcre2_10.49_aarch64.deb", 1001320L, "c27995e5f52b8ecc9b8b3e662eb08e49f82a18bfd3f34343936acc7b23964724"),
    )

    val x86_64: List<Pkg> = listOf(
        Pkg("clang", "pool/main/c/clang/clang_21.1.8-3_x86_64.deb", 33150040L, "923616704b12bce7679b6b41b7c4a6655823fc67cc99c020ddf9ea5721ac4ee0"),
        Pkg("libandroid-glob", "pool/main/liba/libandroid-glob/libandroid-glob_0.6-3_x86_64.deb", 7256L, "33b5d2ce934e89d50363e7ea267cea697da937d14de9fcea78cc7271956ef86e"),
        Pkg("libc++", "pool/main/libc/libc++/libc++_30_x86_64.deb", 367792L, "c9bcd9a8067a19c9c0e4893a72d314a2e37d6b67ce8dd05c67b9bbacad044b4f"),
        Pkg("libcompiler-rt", "pool/main/libc/libcompiler-rt/libcompiler-rt_21.1.8-3_x86_64.deb", 3103888L, "cdc37a52e2c918debd01dd834c41cd86148898ce21f99f289ee79a5f1360b42c"),
        Pkg("libffi", "pool/main/libf/libffi/libffi_3.8.0_x86_64.deb", 40568L, "59121ca4bc5f5735d7bb603bd99548983064e8fde97d236e97122cb87d3452a3"),
        Pkg("libiconv", "pool/main/libi/libiconv/libiconv_1.19_x86_64.deb", 564352L, "880e9f423b448316a4951ffca3ffcd626d79538042b60ce2c3a821b9650c594c"),
        Pkg("libllvm", "pool/main/libl/libllvm/libllvm_21.1.8-3_x86_64.deb", 33795588L, "4b3bc509e727fc41c45682795129f29922b6f931e7391b6b287bd4c14bccdd7a"),
        Pkg("liblzma", "pool/main/libl/liblzma/liblzma_5.8.4_x86_64.deb", 199316L, "100ea7503a0b9ecffa45e1f168d035651f2eb7aedbebe71dd21fc0da4a84ef16"),
        Pkg("libxml2", "pool/main/libx/libxml2/libxml2_2.15.4-1_x86_64.deb", 470380L, "b25b5b18185b4d9f61fc63d2d8ec11fadb5755b42e01c6afef9f5ad2abd6fb78"),
        Pkg("lld", "pool/main/l/lld/lld_21.1.8-3_x86_64.deb", 3091428L, "970ea37e44d0b398dca785ef276bbf35a6e0993ef6700e11f15df599c06358cd"),
        Pkg("llvm", "pool/main/l/llvm/llvm_21.1.8-3_x86_64.deb", 16663144L, "3774bb652b358fe78c03a9ce6b5e47b8bb2a54a6a18ccdab89c3faaebb357ebb"),
        Pkg("ncurses", "pool/main/n/ncurses/ncurses_6.6.20260307+really6.5.20250830_x86_64.deb", 570036L, "3f30f53c6a41c8450d146d4d42611a44be6ba0a8de1e8bb4dc903109a5fc3ff1"),
        Pkg("ndk-sysroot", "pool/main/n/ndk-sysroot/ndk-sysroot_30_x86_64.deb", 1996196L, "a6e21596cf15b35e87d1238b8b81dc3676ec065b9cac98ffbf8e987f5e3c7e50"),
        Pkg("zlib", "pool/main/z/zlib/zlib_1.3.2_x86_64.deb", 73316L, "c61b089dd30981452f5953b2bad4c4e7857062b2abd971f87fb0aec441bc02f4"),
        Pkg("zstd", "pool/main/z/zstd/zstd_1.5.7-1_x86_64.deb", 450320L, "a76ba6c3d8742819bf4fff7780eb2e022269412700fc8f4471f530cc0d81833f"),
        Pkg("lldb", "pool/main/l/lldb/lldb_21.1.8-3_x86_64.deb", 5889836L, "7bf87158cb80fac26636236de563ecb0756c71aea8760f67f6f73d20c1cefe0e"),
        Pkg("libandroid-spawn", "pool/main/liba/libandroid-spawn/libandroid-spawn_0.3_x86_64.deb", 16304L, "778b109cb78719faaae0643eee943146a5ab1056bf607036c5ea258636d11868"),
        Pkg("libedit", "pool/main/libe/libedit/libedit_20260512-3.1-0_x86_64.deb", 84052L, "e241cb0b61b4501b8d401ffa9712958de25af3ad9d2d07241ab79812c99b8ed2"),
        Pkg("python", "pool/main/p/python/python_3.14.8_x86_64.deb", 5105140L, "84f11d933bd7ec2b26b2aeaf1f2163ebfd8a9d87d27a342d80f46fbee90f1bcd"),
        Pkg("ncurses-ui-libs", "pool/main/n/ncurses-ui-libs/ncurses-ui-libs_6.6.20260307+really6.5.20250830_x86_64.deb", 35564L, "1193618e18f579eb86064e00648d80648eaec5da70c0a5b944ac1315d209d16e"),
        Pkg("readline", "pool/main/r/readline/readline_8.3.6_x86_64.deb", 302176L, "e9684798d13ede05f785315f68d3ff739563db2abef0e73db4dc9b8e17ded368"),
        Pkg("libsqlite", "pool/main/libs/libsqlite/libsqlite_3.54.1_x86_64.deb", 815296L, "b064739a8f4f1a67c55b3edc444688f9973a6c9ba5a1d2d4cc277e5eed08e375"),
        Pkg("openssl", "pool/main/o/openssl/openssl_1:3.6.5_x86_64.deb", 2164136L, "540f144592d23d35672976e175ede1b5d8cf464f153f646df5d4e6dcd8491a15"),
        Pkg("libbz2", "pool/main/libb/libbz2/libbz2_1.0.8-8_x86_64.deb", 27564L, "f6f81d38a40c1626202da1e87727e5a3e6de296b1c0eb252af8948646b164ca0"),
        Pkg("libexpat", "pool/main/libe/libexpat/libexpat_2.9.0_x86_64.deb", 105928L, "4af6fa2a319696055d9b317270f6f7b54170159340e776cec53ed1ba09770293"),
        Pkg("libcrypt", "pool/main/libc/libcrypt/libcrypt_0.2-6_x86_64.deb", 8808L, "c424f96ce977cf2e8aa44925a852fd4c6c63564490a100cc44f63b71afd943e2"),
        Pkg("gdbm", "pool/main/g/gdbm/gdbm_1.26-1_x86_64.deb", 155484L, "af6c89b403d42a98898c665fc2c48da59a7d20e6e26f651a654790661844001f"),
        Pkg("libandroid-support", "pool/main/liba/libandroid-support/libandroid-support_29-1_x86_64.deb", 10968L, "665900760c05959ec076082a0941f05bd452f301e5a70bdfa7383fd3404d44d5"),
        Pkg("libandroid-posix-semaphore", "pool/main/liba/libandroid-posix-semaphore/libandroid-posix-semaphore_0.1-4_x86_64.deb", 3984L, "4bde3f8bc00fa59761544593f0606a05e4b449801f1c79038c42ce66988d0eb0"),
        Pkg("ca-certificates", "pool/main/c/ca-certificates/ca-certificates_1:2026.10.20-1_all.deb", 110132L, "ab8a7fe63293b455c02399ee125eb8a0041e430ccfdf89a5be8317522fdf9107"),
        Pkg("git", "pool/main/g/git/git_2.56.0_x86_64.deb", 4656948L, "9af296495286bffe22f8abda910c29fd09e561ddc668c2d45c94785b91cbb129"),
        Pkg("less", "pool/main/l/less/less_710_x86_64.deb", 149868L, "7aa5f3d98f849e810f61b7b5b3a26d9ef763461470fe6331848013aea15eb5a3"),
        Pkg("libcurl", "pool/main/libc/libcurl/libcurl_8.23.0_x86_64.deb", 1084840L, "fa71ce8eca3d0aa48a748fc60e4519351fc9c4d51b20cac5722190cb002cfd1c"),
        Pkg("libnghttp2", "pool/main/libn/libnghttp2/libnghttp2_1.70.0_x86_64.deb", 98456L, "7378c2e54518d0bd8cd349f6f89148a7feaef7e42196efcc0db237767319cdca"),
        Pkg("libnghttp3", "pool/main/libn/libnghttp3/libnghttp3_1.18.0_x86_64.deb", 73168L, "bd9dc28e1e7593837dae5bb6747ca95de1cfb8da78d86009cbeb18fc6464fc0e"),
        Pkg("libngtcp2", "pool/main/libn/libngtcp2/libngtcp2_1.25.0_x86_64.deb", 191428L, "d8232b10e8ab9129f4a0c1a5c8fc4591f11c74d99e5fd4d24121abbea65af5b7"),
        Pkg("libssh2", "pool/main/libs/libssh2/libssh2_1.11.1-2_x86_64.deb", 223300L, "00db1c1497e8703281efded7f1f2a63824b145c980d9ec309ae0ab7ccb9ce1c5"),
        Pkg("pcre2", "pool/main/p/pcre2/pcre2_10.49_x86_64.deb", 1061556L, "4a6f66ac12565342897ce9b5cd11ba8ce6fce1fd1a91ae679c3468d7fc2ee541"),
    )

    fun forAbi(abi: String): List<Pkg> = when {
        abi.startsWith("arm64") -> aarch64
        abi.startsWith("x86_64") -> x86_64
        else -> emptyList()
    }
}
