package cn.toside.music.mobile;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;

import cn.toside.music.mobile.services.NotificationPermissionRequester;
import cn.toside.music.mobile.services.PermissionHelper;
import cn.toside.music.mobile.services.QMediaSessionManager;
import cn.toside.music.mobile.utils.CachePackage;
import cn.toside.music.mobile.utils.CryptoPackage;
import cn.toside.music.mobile.utils.LyricPackage;
import cn.toside.music.mobile.utils.PermissionUtils;
import cn.toside.music.mobile.utils.UtilsPackage;
import cn.toside.music.mobile.utils.UserApiPackage;

import com.amazonaws.auth.profile.internal.BooleanHelper;
import com.facebook.react.ReactApplication;
import com.facebook.react.ReactHost;
import com.facebook.react.ReactNativeHost;
import com.facebook.react.ReactPackage;
import com.facebook.react.defaults.DefaultReactHost;
import com.facebook.react.shell.MainReactPackage;
import com.reactnativenavigation.react.NavigationApplication;
import com.reactnativenavigation.react.NavigationReactNativeHost;
import io.noties.lyricon.provider.LyriconApi;

import java.util.Arrays;
import java.util.List;

public class MainApplication extends NavigationApplication implements ReactApplication {

    private final ReactNativeHost mReactNativeHost = new NavigationReactNativeHost(this) {
        @Override
        public String getJSMainModuleName() {
            return "index";
        }

        @Override
        public boolean getUseDeveloperSupport() {
            return BuildConfig.DEBUG;
        }

        @Override
        public List<ReactPackage> getPackages() {
            return Arrays.asList(
                    new MainReactPackage(),
                    new CryptoPackage(),
                    new CachePackage(),
                    new UserApiPackage(),
                    new LyricPackage(),
                    new UtilsPackage()
            );
        }

        @Override
        public boolean isHermesEnabled() {
            return true;
        }

        @Override
        public boolean isNewArchEnabled() {
            return true;
        }
    };

    @Override
    protected ReactNativeHost getReactNativeHost() {
        return mReactNativeHost;
    }

    @Override
    public ReactHost getReactHost() {
        return DefaultReactHost.getDefaultReactHost(this, mReactNativeHost);
    }

    public static void initialize(Context context) {
        // 初始化 Lyricon
        LyriconApi.getInstance().initialize(context);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        // 请求通知权限
        NotificationPermissionRequester.getInstance().requestNotificationPermission(this);
        boolean hasNotificationPermission = PermissionHelper.getInstance().hasNotificationPermission(this);

        if (!hasNotificationPermission) {
            // 无通知权限，不初始化 Service
            return;
        }

        // 初始化 MediaSession（仅在有通知权限时）
        QMediaSessionManager.getInstance().init(this);

        // 初始化 Service（仅在有通知权限时）
        Services.getInstance().init(this);

        // 检查启动 Intent action（媒体按钮等，仅在有通知权限时）
        // 注：Application 无 getIntent，媒体 Intent 由 QMediaSessionManager 的 BroadcastReceiver 处理。
    }

    @Override
    public void onTerminate() {
        super.onTerminate();
        // 清理资源
        QMediaSessionManager.getInstance().destroy();
        Services.getInstance().destroy();
    }
}