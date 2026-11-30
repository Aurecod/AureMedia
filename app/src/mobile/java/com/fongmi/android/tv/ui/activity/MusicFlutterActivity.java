package com.fongmi.android.tv.ui.activity;

import com.ryanheise.audioservice.AudioServiceActivity;

/**
 * 音乐版块承载（Flutter 模块嵌入）。
 *
 * 加载 flutter_music（AureMedia flutter_music 模块）的 Dart 入口 main()，
 * 即栖弦音乐 UI（发现/播放/歌词/歌单/设置/音源管理全部复用）。
 *
 * 继承 AudioServiceActivity（audio_service 的 FlutterActivity 子类）以支持
 * 后台播放（媒体通知 / 耳机控制 / 桌面歌词小组件）。
 *
 * flutter_music 的 AAR（flutter build aar 产物）由 AureMedia 依赖；
 * 本 Activity 是 Flutter 模块的宿主入口（add-to-app）。
 *
 * @author AureMedia
 */
public class MusicFlutterActivity extends AudioServiceActivity {
    // Flutter 引擎由 FlutterActivity 默认创建，加载 flutter_music 模块的 main()。
}
