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
const moduleRoot2 = path.join(__dirname, '..', 'node_modules')
const genericOut = []
const fixBuildGradle = (source) => {
  const changes = []
  let next = source
  if (next.indexOf('com.facebook.react:react-native') !== -1) {
    next = next.replace(/com\.facebook\.react:react-native:?\+?/g, 'com.facebook.react:react-android')
    changes.push('react-native -> react-android')
  }
  if (next.indexOf('node_modules/react-native/android') !== -1) {
    next = next.replace(/maven\s*\{[\s\S]*?node_modules\/react-native\/android[\s\S]*?\}\s*/g, '')
    changes.push('removed local maven')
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

if (stripped.length > 0) {
  console.log(`[patch-android] AGP 9 内置 Kotlin，已移除 kotlin 插件声明：${stripped.join(', ')}`)
}
