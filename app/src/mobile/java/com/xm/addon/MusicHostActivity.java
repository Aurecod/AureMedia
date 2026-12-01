package com.xm.addon;

import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

/**
 * 音乐版块宿主：打开内嵌的 Q-music（React Native，lx-music 音源 + track-player）。
 * <p>
 * 对照参考 APK 的 com.xm.addon.MusicHostActivity：Q-music 作为 RN 模块嵌入，
 * 本 Activity 负责启动 Q-music 的 MainActivity（cn.toside.music.mobile.MainActivity，
 * wix react-native-navigation 的 NavigationActivity）。
 */
public class MusicHostActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ctx.init(this);
        // Q-music 全屏 RN 界面（cn.toside.music.mobile.MainActivity）
        startActivity(new Intent(this, cn.toside.music.mobile.MainActivity.class));
        finish();
    }
}
