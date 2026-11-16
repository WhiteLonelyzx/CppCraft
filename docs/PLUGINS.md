# 插件与自增强(v1.4.0 调研记录)

> 目标是让编码代理持续变强:每轮先盘点已有工具,再检索能补短板的 MCP / Skill,
> 最后把"能自己造的部分"造成本仓库里的小工具。

## 1. 已在会话中可用的能力

| 类型 | 名称 | 用途 |
| --- | --- | --- |
| MCP | `android_emulator`(23 个工具) | 构建/安装/启动、UI Automator 描述与点按、截图、logcat、崩溃报告 |
| MCP | `jadx` | APK/DEX 反编译、清单/资源读取 |
| MCP | `wincu`(Windows computer use) | 桌面窗口截图/点击 |
| Skill | `android-dev` | 上面的 MCP 的工作流约定 |
| Skill | `android-apk-mod` | 免 Gradle 改包/签名 |
| Skill | `dsh-adb-crash-analysis` | 崩溃现场结构化分析 |
| Skill | `refactor-insight` | 代码坏味道与重构顺序 |
| shell | `pwsh` + adb + gradle | 这一轮实际主要靠它:构建、推送、截图、日志 |

## 2. 外部调研到的候选插件(可作为下一轮增强)

| 候选 | 形态 | 能补什么 | 备注 |
| --- | --- | --- | --- |
| [clangd MCP server](https://socket.dev/npm/package/@iflow-mcp/felipeerias-clangd-mcp-server) | npm/MCP | 基于 clangd 的 C/C++ 定义跳转、引用、诊断、符号搜索 | 对本仓库的 native/工具链代码分析有用;也可反过来验证 App 内的 clang 补全 |
| [compose-preview(Skill)](https://skillsmp.com/creators/yschimke/skills/plugins-compose-skills-skills-compose-preview) | Agent Skill | Compose 预览截图工作流,做 UI 走查 | 与现有的 emulator 截图流程互补 |
| [android-pilot-mcp](https://www.npmjs.com/package/android-pilot-mcp) | npm/MCP | 更丰富的设备自动化(点击/滑动/元素定位) | 当前 `android_emulator` 已覆盖大部分 |
| [androidbuild-mcp](https://www.npmjs.com/package/@asjackson/androidbuild-mcp) | npm/MCP | Gradle 构建/测试封装 | 当前用 `gradle.bat` 直连,收益有限 |
| 官方 [Model Context Protocol](https://modelcontextprotocol.io) 生态 | MCP | 任意 stdio server 接入统一协议 | 需要宿主侧配置 `mcpServers` |

### 接入方式(需宿主配置)

MCP server 由宿主(DSH)启动,不能由本会话内的程序自行注册。通用的客户端配置形如:

```json
{
  "mcpServers": {
    "clangd": {
      "command": "npx",
      "args": ["-y", "clangd-mcp-server", "--compile-commands-dir", "D:/path/to/build"]
    },
    "compose-preview": {
      "command": "node",
      "args": ["C:/path/to/compose-preview-server.js"]
    }
  }
}
```

本会话只暴露了 `list_mcp_resources` / `read_mcp_resource`(读取已挂载 server 的资源),
没有安装入口;因此上述插件本轮**没有实际接入**,仅作为下一轮的接入清单。
如果宿主把 clangd MCP 挂上,我下一步会用它做:C++ 符号定义/引用查询、以及给 App 内
"跳转到定义"功能校对结果。

## 3. 本轮自建的工具:`tools/uicapture.ps1`

与其等外部插件,先把最常用的"看界面"做成可复用工具:

```powershell
# 抓一张截图
powershell -File tools/uicapture.ps1 -Action capture -Name projects-light

# 与基线比较(首次自动建立基线)
powershell -File tools/uicapture.ps1 -Action snap -Name workspace

# 两张图做像素差异,输出 diff 图
powershell -File tools/uicapture.ps1 -Action diff -A shots/a.png -B shots/b.png -Out shots/diff.png
```

实测(深色主题 vs 浅色主题):`CHANGED 99.95%  bbox=(0,0)-(1079,2339)`,并生成
"紫=变化、灰=未变"的差异图 `shots/ui-diff.png`。
用途:UI 改动后快速确认"只有预期区域变了",避免靠肉眼反复比对整屏。

## 4. 下一轮的增强计划

1. 接入 clangd MCP:为 App 的"跳转到定义/引用"提供权威结果对照。
2. 用 `uicapture.ps1` 的基线机制给主要界面建 5 张基线图,做回归检查。
3. 评估 compose-preview Skill:在 PC 侧渲染 Compose 预览,减少真机截图往返。
4. 若宿主允许,补一个 `adb-shell` MCP(把长命令拆成结构化工具),减少一次性长脚本。
