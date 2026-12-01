package cn.toside.music.mobile;

import com.facebook.react.ReactApplication;
import com.facebook.react.ReactHost;
import com.facebook.react.ReactNativeHost;
import com.facebook.react.ReactPackage;
import com.facebook.react.defaults.DefaultReactHost;
import com.facebook.react.shell.MainReactPackage;
import com.reactnativenavigation.NavigationApplication;
import com.reactnativenavigation.NavigationPackage;
import com.reactnativenavigation.react.NavigationReactNativeHost;

import java.util.Arrays;
import java.util.List;

import cn.toside.music.mobile.cache.CachePackage;
import cn.toside.music.mobile.crypto.CryptoPackage;
import cn.toside.music.mobile.lyric.LyricPackage;
import cn.toside.music.mobile.userApi.UserApiPackage;
import cn.toside.music.mobile.utils.UtilsPackage;

// Q-music 音乐版块 MainApplication（RN 0.88 + RNN 8.8.11 嵌入 AureMedia）。
// 对照 GitHub Q-music 源码（android 分支）：不引用 services/aws/lyricon 包（源码没有），
// 只注册 Q-music 手动包 + RNN NavigationPackage + RN 核心 MainReactPackage。
// RN 0.88 移除 PackageList / ReactNativeFlipper / DefaultNewArchitectureEntryPoint.load()，
// autolinking 库需在 getPackages() 手动注册（RNN 已注册；其余库若缺失再补）。
public class MainApplication extends NavigationApplication implements ReactApplication {

  private final ReactNativeHost mReactNativeHost =
      new NavigationReactNativeHost(this) {
        @Override
        public boolean getUseDeveloperSupport() {
          return BuildConfig.DEBUG;
        }

        @Override
        protected List<ReactPackage> getPackages() {
          return Arrays.asList(
              new MainReactPackage(null),
              new NavigationPackage(),
              new CachePackage(),
              new LyricPackage(),
              new UtilsPackage(),
              new CryptoPackage(),
              new UserApiPackage());
        }

        @Override
        protected String getJSMainModuleName() {
          return "index";
        }

        @Override
        protected boolean isNewArchEnabled() {
          // gradle.properties newArchEnabled=false（旧架构 paper）
          return false;
        }

        @Override
        protected Boolean isHermesEnabled() {
          return true;
        }
      };

  @Override
  public ReactNativeHost getReactNativeHost() {
    return mReactNativeHost;
  }

  @Override
  public ReactHost getReactHost() {
    return DefaultReactHost.getDefaultReactHost(this, mReactNativeHost);
  }
}