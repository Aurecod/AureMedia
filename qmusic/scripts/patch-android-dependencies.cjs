// 固定版本原生依赖的兼容补丁，安装依赖及本地构建前执行，避免只修改 node_modules。
const fs = require('node:fs')
const path = require('node:path')

function patch(relative, before, after) {
  const file = path.join(__dirname, '..', 'node_modules', relative)
  if (!fs.existsSync(file)) {
    // 依赖包结构变化（如官方 vs fork 路径不同）：跳过，不中断安装。
    console.warn(`[patch-android] 跳过（文件不存在）：${relative}`)
    return
  }
  const source = fs.readFileSync(file, 'utf8')
  const normalized = source.replace(/\r\n/g, '\n')
  if (normalized.includes(after)) return
  if (!normalized.includes(before)) {
    // RN 升级后依赖内容可能已变化：跳过该补丁，不再中断安装。
    console.warn(`[patch-android] 跳过（依赖已变化）：${relative}`)
    return
  }
  const result = normalized.replace(before, after)
  fs.writeFileSync(file, source.includes('\r\n') ? result.replace(/\n/g, '\r\n') : result)
}

// RN 0.73 的插件把 Gradle 8.11+ 的 API 弃用警告当成错误；只解除该插件的警告升级。
patch('@react-native/gradle-plugin/build.gradle.kts',
  '    allWarningsAsErrors = true',
  '    allWarningsAsErrors = false // Q-music: Gradle 8.11 compatibility')

// 系统再次 startService 时不能重建 MusicManager，否则旧播放实例与绑定对象脱节。
patch('react-native-track-player/android/src/main/java/com/guichaguri/trackplayer/service/MusicService.java',
  '        manager = new MusicManager(this);\n        handler = new Handler();',
  '        if (manager == null) {\n            manager = new MusicManager(this);\n            handler = new Handler();\n        }')

const metadataManager = 'react-native-track-player/android/src/main/java/com/guichaguri/trackplayer/service/metadata/MetadataManager.java'
// target 31+ 必须声明 PendingIntent 的可变性；打开播放器不需要可变 Intent。
patch(metadataManager,
  'PendingIntent.getActivity(context, 0, openApp, PendingIntent.FLAG_CANCEL_CURRENT)',
  'PendingIntent.getActivity(context, 0, openApp, PendingIntent.FLAG_CANCEL_CURRENT | PendingIntent.FLAG_IMMUTABLE)')

// 同时支持播放/暂停时声明切换语义，供系统媒体卡及耳机按键使用。
patch(metadataManager,
  '        pb.setActions(actions);',
  '        long sessionActions = actions;\n' +
  '        if ((actions & PlaybackStateCompat.ACTION_PLAY) != 0 && (actions & PlaybackStateCompat.ACTION_PAUSE) != 0) {\n' +
  '            sessionActions |= PlaybackStateCompat.ACTION_PLAY_PAUSE;\n' +
  '        }\n' +
  '        pb.setActions(sessionActions);')

// 暂停状态的预加载在播放器内叫 CONNECTING；系统媒体卡会把它当成播放中。
// 媒体会话单独归一为 PAUSED，并停止进度外推，保留 JS 的加载事件语义。
patch(metadataManager,
  '        pb.setState(playback.getState(), playback.getPosition(), playback.getRate());',
  '        int sessionState = playback.getState();\n' +
  '        if (sessionState == PlaybackStateCompat.STATE_CONNECTING) sessionState = PlaybackStateCompat.STATE_PAUSED;\n' +
  '        float sessionSpeed = sessionState == PlaybackStateCompat.STATE_PLAYING ? playback.getRate() : 0f;\n' +
  '        pb.setState(sessionState, playback.getPosition(), sessionSpeed);')

// 曲目信息可能跨桥延迟到达，通知按钮必须取原生此刻的状态，不采用旧 JS 快照。
patch(metadataManager,
  '        updatePlayback(isPlaying);',
  '        updatePlayback(Utils.isPlaying(playback.getState()));')

// AGP 9.0+ 内置 Kotlin 支持，apply kotlin-android 插件会直接报错。
// 扫描所有 RN 原生库的 android/build.gradle，移除该插件声明。
const KOTLIN_PLUGIN_PATTERNS = [
  /^\s*apply\s+plugin\s*:\s*['"]kotlin-android['"]\s*\r?\n/m,
  /^\s*apply\s+plugin\s*:\s*['"]org\.jetbrains\.kotlin\.android['"]\s*\r?\n/m,
  /^\s*apply\s+plugin\s*:\s*['"]org\.jetbrains\.kotlin['"]\s*\r?\n/m,
]

function stripKotlinPlugin(file) {
  let source = fs.readFileSync(file, 'utf8')
  for (const re of KOTLIN_PLUGIN_PATTERNS) {
    if (re.test(source)) {
      const result = source.replace(re, '')
      fs.writeFileSync(file, result)
      return true
    }
  }
  return false
}

function stripKotlinPlugins(root, depth, out) {
  if (depth > 3) return out
  let entries = []
  try { entries = fs.readdirSync(root, { withFileTypes: true }) } catch { return out }
  for (const entry of entries) {
    if (entry.name.startsWith('.')) continue
    const full = path.join(root, entry.name)
    if (!entry.isDirectory()) continue
    if (entry.name === 'node_modules' && depth >= 3) continue
    const candidate = path.join(full, 'android', 'build.gradle')
    if (fs.existsSync(candidate)) {
      if (stripKotlinPlugin(candidate)) {
        out.push(path.relative(path.join(__dirname, '..'), candidate))
      }
    }
    stripKotlinPlugins(full, depth + 1, out)
  }
  return out
}

const stripped = stripKotlinPlugins(path.join(__dirname, '..', 'node_modules'), 0, [])
// ── RN 0.88 / AGP 9 通用 build.gradle 适配 ─────────────────────────────────
// autolinking 会 include 每个 RN 库的 android 目录作为子项目，它们的 build.gradle
// 仍是 RN 0.7x 时代配置：
//   1) com.facebook.react:react-native 坐标（RN 0.88 已改 react-android）
//   2) 本地 maven ../node_modules/react-native/android（RN 0.88 的 android 不在 npm 包里）
//   3) android 块 compileSdkVersion（AGP 9 只认 compileSdk）
// 注意：compileSdkVersion 用行首锚定替换，避免误改 rootProject.ext.compileSdkVersion。
// 括号平衡移除含 reactNativeAndroidRoot / node_modules/react-native/android 的 repositories { } 块
// （RN 0.7x 库的 reactNativeAndroidRoot 逻辑，Gradle 9 repositories DSL 不接受 def/if/new File）。
function removeReactNativeRepositories(source) {
  const out = []
  let i = 0
  const n = source.length
  while (i < n) {
    const rIdx = source.indexOf('repositories', i)
    if (rIdx === -1) { out.push(source.slice(i)); break }
    const braceIdx = source.indexOf('{', rIdx)
    if (braceIdx === -1) { out.push(source.slice(i)); break }
    let depth = 1
    let j = braceIdx + 1
    while (j < n && depth > 0) {
      if (source[j] === '{') depth++
      else if (source[j] === '}') depth--
      j++
    }
    const block = source.slice(rIdx, j)
    if (/reactNativeAndroidRoot|node_modules\/react-native\/android/.test(block)) {
      out.push(source.slice(i, rIdx))
      i = j
    } else {
      out.push(source.slice(i, j))
      i = j
    }
  }
  return out.join('')
}

const moduleRoot2 = path.join(__dirname, '..', 'node_modules')
const genericOut = []
const fixBuildGradle = (source) => {
  const changes = []
  let next = source
  // lookahead 限定后跟 : + 空白 引号 右括号，避免误伤 com.facebook.react:react-native-gradle-plugin
  // （RN 0.88 的 gradle-plugin 不经 maven 发布，那个 classpath 由下面的 RNN 专用适配整行移除）
  const rnDepRe = /com\.facebook\.react:react-native(?=[:+\s'"\)\]\}]|$)/g
  if (rnDepRe.test(next)) {
    next = next.replace(rnDepRe, 'com.facebook.react:react-android')
    changes.push('react-native -> react-android')
  }
  // RN 0.88 的 react-android 是 mavenCentral 依赖（com.facebook.react:react-android:0.88.1），
  // 不是 RN 0.7x 的本地 maven（../node_modules/react-native/android）。RN 0.7x 库的
  // repositories { } 块用 reactNativeAndroidRoot 逻辑（含 def/if/new File），Gradle 9 的
  // repositories DSL 不接受这些语句（编译报 Unexpected input）。整个块括号平衡移除。
  if (next.indexOf('node_modules/react-native/android') !== -1 || next.indexOf('reactNativeAndroidRoot') !== -1) {
    next = removeReactNativeRepositories(next)
    changes.push('removed local maven (reactNativeAndroidRoot repositories block)')
  }
  // Gradle 9 移除了 RepositoryHandler.jcenter()（该仓库已关闭，内容并入 mavenCentral）
  if (next.indexOf('jcenter()') !== -1) {
    next = next.replace(/jcenter\s*\(\s*\)/g, 'mavenCentral()')
    changes.push('jcenter() -> mavenCentral()')
  }
  const sdkRe = /^[ \t]*compileSdkVersion[ \t]+/gm
  if (sdkRe.test(next)) {
    next = next.replace(sdkRe, 'compileSdk ')
    changes.push('compileSdkVersion -> compileSdk')
  }
  return { next, changes }
}
const visit2 = (dir, depth) => {
  if (depth > 4) return
  let entries = []
  try { entries = fs.readdirSync(dir, { withFileTypes: true }) } catch { return }
  for (const entry of entries) {
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) { visit2(full, depth + 1); continue }
    if (entry.name !== 'build.gradle' && entry.name !== 'build.gradle.kts') continue
    if (!fs.existsSync(full)) continue
    let source
    try { source = fs.readFileSync(full, 'utf8') } catch { continue }
    const rel = path.relative(moduleRoot2, full)
    const { next, changes } = fixBuildGradle(source)
    if (next !== source) {
      fs.writeFileSync(full, next)
      genericOut.push(`${rel}: ${changes.join(', ')}`)
    }
  }
}
visit2(moduleRoot2, 0)
if (genericOut.length > 0) {
  console.log(`[patch-android] RN 0.88 / AGP 9 通用适配：${genericOut.length} 个 build.gradle`)
  for (const line of genericOut) console.log(`  ${line}`)
}

// ── react-native-navigation 专用适配 RN 0.88 ─────────────────────────────────
// RNN 8.x 用 buildscript classpath 方式引入 RN 插件：
//   classpath("com.facebook.react:react-android-gradle-plugin")   // 无版本
//   classpath 'com.android.tools.build:gradle'                     // 无版本
// 这两个坐标在 RN 0.88 下不可用：
//   - react-android-gradle-plugin 不在 mavenCentral（RN 0.88 只经 npm 包
//     @react-native/gradle-plugin 以 includeBuild 方式提供）
//   - 无版本号在 Gradle 9 下直接解析失败
// 改为 plugins 块（从 settings.gradle 的 includeBuild 解析），并移除这两条 classpath。
const rnnBuild = path.join(__dirname, '..', 'node_modules', 'react-native-navigation', 'android', 'build.gradle')
if (fs.existsSync(rnnBuild)) {
  let src = fs.readFileSync(rnnBuild, 'utf8')
  const rnnChanges = []
  // 1) 移除两条不可用的 classpath（RN 插件 + AGP 无版本）
  src = src.replace(/[\t ]*classpath\s*\(\s*"com\.facebook\.react:react-(?:native|android)-gradle-plugin"\s*\)\s*\n/g, '')
  src = src.replace(/[\t ]*classpath\s*['"]com\.android\.tools\.build:gradle['"]\s*\n/g, '')
  // 2) apply plugin: 改 plugins 块（includeBuild 只提供 plugins 块解析路径）
  if (src.indexOf('apply plugin: \'com.android.library\'') !== -1 || src.indexOf('apply plugin: "com.android.library"') !== -1) {
    src = src.replace(/[\t ]*apply\s+plugin\s*:\s*['"]com\.android\.library['"]\s*\n/g, '')
    src = src.replace(/[\t ]*apply\s+plugin\s*:\s*['"]com\.facebook\.react['"]\s*\n/g, '')
    const pluginsBlock = 'plugins {\n    id "com.android.library"\n}\n\n'
    // Gradle 要求 buildscript 块先于 plugins 块，所以插到 buildscript 之后。
    // 用 allprojects { 作为锚点（它在 buildscript 之后），否则插到 apply plugin 之前。
    const apIdx = src.indexOf('allprojects {')
    const anchorIdx = apIdx === -1 ? -1 : apIdx
    src = anchorIdx === -1 ? src : src.slice(0, anchorIdx) + pluginsBlock + src.slice(anchorIdx)
    rnnChanges.push('plugins 块声明 com.android.library + com.facebook.react')
  }
  fs.writeFileSync(rnnBuild, src)
  if (rnnChanges.length > 0) {
    console.log(`[patch-android] RNN RN 0.88 适配：${rnnChanges.join('; ')}`)
  }
}

// ── 其余 RN 库 buildscript 的 AGP classpath 版本统一到根 AGP ───────────────
// 子项目 buildscript 里的 com.android.tools.build:gradle 若带旧版本（7.x/8.x），
// 与根 AGP 冲突。统一替换为空（依赖根 buildscript 的 AGP classpath）。
const agpClasspathRe = /[ \t]*classpath\s*[\("']+com\.android\.tools\.build:gradle:[^"')\s]*[\)'\"]+\s*\n/g
const agpRoot = path.join(__dirname, '..', 'node_modules')
const agpOut = []
const visitAgp = (dir, depth) => {
  if (depth > 4) return
  let entries = []
  try { entries = fs.readdirSync(dir, { withFileTypes: true }) } catch { return }
  for (const entry of entries) {
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) { visitAgp(full, depth + 1); continue }
    if (entry.name !== 'build.gradle' && entry.name !== 'build.gradle.kts') continue
    if (!fs.existsSync(full)) continue
    let source
    try { source = fs.readFileSync(full, 'utf8') } catch { continue }
    const next = source.replace(agpClasspathRe, '')
    if (next !== source) {
      fs.writeFileSync(full, next)
      agpOut.push(path.relative(agpRoot, full))
    }
  }
}
visitAgp(agpRoot, 0)
if (agpOut.length > 0) {
  console.log(`[patch-android] 移除子项目 buildscript 的 AGP classpath（统一用根的 AGP）：${agpOut.length} 个`)
  for (const rel of agpOut) console.log(`  ${rel}`)
}

if (stripped.length > 0) {
  console.log(`[patch-android] AGP 9 内置 Kotlin，已移除 kotlin 插件声明：${stripped.join(', ')}`)
}

// RN 0.88：com.facebook.react 只能 apply 一次（宿主 app 模块）。它的 privateReact 是全局
// （root）extension，库模块再 apply 会报 "Cannot add extension with name 'privateReact'"。
// 库模块的 RN 支持由 autolinking 的依赖替换提供，不需要 apply 该插件。
// 只移除 apply / plugins id，不改 implementation("com.facebook.react:react-android") 依赖。
const reactApplyRemove = /(?:apply\s+plugin:\s*(?:"com\.facebook\.react"|'com\.facebook\.react')[^\n]*\n|^[ \t]*id\s+(?:"|')com\.facebook\.react("|')\s*\n)/gm
const reactRoot = path.join(__dirname, '..', 'node_modules')
const reactRemoved = []
const visitReact = (dir, depth) => {
  if (depth > 4) return
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) { visitReact(full, depth + 1); continue }
    if (entry.name !== 'build.gradle' && entry.name !== 'build.gradle.kts') continue
    if (!fs.existsSync(full)) continue
    let source
    try { source = fs.readFileSync(full, 'utf8') } catch { continue }
    if (!/com\.facebook\.react/.test(source)) continue
    const next = source.replace(reactApplyRemove, '')
    if (next === source) continue
    fs.writeFileSync(full, next)
    reactRemoved.push(path.relative(reactRoot, full))
  }
}
visitReact(reactRoot, 0)
for (const rel of reactRemoved) {
  console.log(`[patch-android] 移除 RN 0.88 重复 com.facebook.react apply：${rel}`)
}
console.log(`[patch-android] com.facebook.react apply 移除：${reactRemoved.length} 个 build.gradle`)

// AGP 9 移除 android.kotlinOptions() DSL（Kotlin 内置支持，用默认 jvmTarget，
// 与 compileOptions 的 source/targetCompatibility 对齐）。移除所有库的 kotlinOptions 块。
const kotlinOptionsRemove = /\n[ \t]*kotlinOptions\s*\{[^}]*\}[ \t]*\n?/g
const kotlinOptionsRemoved = []
const visitKotlinOpts = (dir, depth) => {
  if (depth > 4) return
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) { visitKotlinOpts(full, depth + 1); continue }
    if (entry.name !== 'build.gradle' && entry.name !== 'build.gradle.kts') continue
    if (!fs.existsSync(full)) continue
    let source
    try { source = fs.readFileSync(full, 'utf8') } catch { continue }
    if (!/kotlinOptions/.test(source)) continue
    const next = source.replace(kotlinOptionsRemove, '')
    if (next === source) continue
    fs.writeFileSync(full, next)
    kotlinOptionsRemoved.push(path.relative(path.join(__dirname, '..'), full))
  }
}
visitKotlinOpts(path.join(__dirname, '..', 'node_modules'), 0)
for (const rel of kotlinOptionsRemoved) {
  console.log(`[patch-android] 移除 AGP 9 kotlinOptions 块：${rel}`)
}
console.log(`[patch-android] kotlinOptions 移除：${kotlinOptionsRemoved.length} 个 build.gradle`)

// RN 0.88 的 com.facebook.react 插件只能 apply 一次（app），库不再有 react { } extension。
// 库的 codegen 配置（jsRootDir/libraryName/codegenJavaPackageName）由 autolinking 从
// package.json 的 codegenConfig 读取（RN 0.88）；且 newArchEnabled=false 用旧架构 paper，
// 不需要 codegen。移除库 build.gradle 里的 react { } 块。
function removeReactBlocks(source) {
  const out = []
  let i = 0
  const n = source.length
  while (i < n) {
    // 匹配独立的 react 标识符（非 react-native / reactNative 等）
    const m = source.slice(i).match(/(^|[^A-Za-z0-9_])react\s*\{/)
    if (!m) { out.push(source.slice(i)); break }
    const start = i + m.index + m[1].length
    const braceIdx = source.indexOf('{', start)
    if (braceIdx === -1) { out.push(source.slice(i)); break }
    let depth = 1
    let j = braceIdx + 1
    while (j < n && depth > 0) {
      if (source[j] === '{') depth++
      else if (source[j] === '}') depth--
      j++
    }
    const block = source.slice(start, j)
    // 只移除 codegen 配置类 react 块（含 jsRootDir / libraryName / codegenJavaPackageName）
    if (/jsRootDir|libraryName|codegenJavaPackageName/.test(block)) {
      out.push(source.slice(i, start))
      i = j
    } else {
      out.push(source.slice(i, j))
      i = j
    }
  }
  return out.join('')
}
const reactBlockRemoved = []
const visitReactBlocks = (dir, depth) => {
  if (depth > 4) return
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) { visitReactBlocks(full, depth + 1); continue }
    if (entry.name !== 'build.gradle' && entry.name !== 'build.gradle.kts') continue
    if (!fs.existsSync(full)) continue
    let source
    try { source = fs.readFileSync(full, 'utf8') } catch { continue }
    if (!/react\s*\{/.test(source)) continue
    const next = removeReactBlocks(source)
    if (next === source) continue
    fs.writeFileSync(full, next)
    reactBlockRemoved.push(path.relative(path.join(__dirname, '..'), full))
  }
}
visitReactBlocks(path.join(__dirname, '..', 'node_modules'), 0)
for (const rel of reactBlockRemoved) {
  console.log(`[patch-android] 移除 RN 0.88 react { } codegen 块：${rel}`)
}
console.log(`[patch-android] react { } 块移除：${reactBlockRemoved.length} 个 build.gradle`)

// AGP 9 默认 buildFeatures.buildConfig = false。含 buildConfigField 的库（如 vector-icons）
// 需启用，否则报 "defaultConfig contains custom BuildConfig fields, but the feature is disabled"。
const buildConfigEnabled = []
const visitBuildConfig = (dir, depth) => {
  if (depth > 4) return
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) { visitBuildConfig(full, depth + 1); continue }
    if (entry.name !== 'build.gradle' && entry.name !== 'build.gradle.kts') continue
    if (!fs.existsSync(full)) continue
    let source
    try { source = fs.readFileSync(full, 'utf8') } catch { continue }
    if (!/buildConfigField/.test(source) || /buildFeatures/.test(source)) continue
    const next = source.replace(/android\s*\{/, 'android {\n  buildFeatures {\n    buildConfig = true\n  }')
    if (next === source) continue
    fs.writeFileSync(full, next)
    buildConfigEnabled.push(path.relative(path.join(__dirname, '..'), full))
  }
}
visitBuildConfig(path.join(__dirname, '..', 'node_modules'), 0)
for (const rel of buildConfigEnabled) {
  console.log(`[patch-android] 启用 buildFeatures.buildConfig：${rel}`)
}
console.log(`[patch-android] buildConfig 启用：${buildConfigEnabled.length} 个 build.gradle`)
