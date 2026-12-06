package com.fongmi.android.tv.music;

import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityMusicPlayBinding;
import com.fongmi.android.tv.music.ui.DownloadPage;
import com.fongmi.android.tv.ui.base.BaseActivity;

/**
 * ★ 下载历史页 —— 对标 CyShineMusic DownloadHistoryPage。
 */
public class DownloadActivity extends BaseActivity {

    private ActivityMusicPlayBinding mBinding;

    @Override
    protected ViewBinding getBinding() {
        if (mBinding == null) {
            mBinding = ActivityMusicPlayBinding.inflate(getLayoutInflater());
        }
        return mBinding;
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        DownloadPage page = new DownloadPage(this);
        // ★ 点已下载条目：应用内播放器播放（对齐栖弦 onPlay），不再 ACTION_VIEW 跳外部播放器
        page.setOnPlay(entry -> {
            try {
                com.fongmi.android.tv.music.model.MusicInfo m =
                    new com.fongmi.android.tv.music.model.MusicInfo();
                m.id = (entry.musicId != null && !entry.musicId.isEmpty())
                    ? entry.musicId : entry.name;
                m.name = entry.name;
                m.singer = entry.singer;
                m.source = com.fongmi.android.tv.music.model.MusicSource.fromCode(entry.source);
                m.meta = new com.fongmi.android.tv.music.model.MusicMeta();
                if (m.id == null || m.id.isEmpty()
                    || m.source == null || m.source == com.fongmi.android.tv.music.model.MusicSource.ALL) {
                    com.fongmi.android.tv.utils.Notify.show("缺少歌曲信息，无法播放");
                    return;
                }
                if (entry.savedPath == null || entry.savedPath.isEmpty()) {
                    com.fongmi.android.tv.utils.Notify.show("该记录没有保存的文件");
                    return;
                }
                // ★ 播放本地下载文件（不重新联网解析），歌名/歌手/专辑读文件标签
                com.fongmi.android.tv.music.play.MusicPlayback.playLocal(
                    this, m, entry.savedPath);
            } catch (Throwable t) {
                com.fongmi.android.tv.utils.Notify.show("播放失败：" + t.getMessage());
            }
        });
        mBinding.root.removeAllViews();
        mBinding.root.addView(page.build(), new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @Override
    protected void initEvent() {
    }
}
