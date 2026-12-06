package com.fongmi.android.tv.ui.dialog;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;
import androidx.media3.common.MediaMetadata;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.DanmakuApi;
import com.fongmi.android.tv.bean.Danmaku;
import com.fongmi.android.tv.databinding.DialogDanmakuSearchBinding;
import com.fongmi.android.tv.databinding.ViewPlaybackSearchBinding;
import com.fongmi.android.tv.impl.DanmakuListener;
import com.fongmi.android.tv.player.PlayerManager;
import com.fongmi.android.tv.setting.DanmakuSetting;
import com.fongmi.android.tv.ui.adapter.DanmakuAdapter;
import com.fongmi.android.tv.ui.custom.SpaceItemDecoration;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Util;
import com.google.android.material.sidesheet.SideSheetDialog;

import java.util.List;
import java.util.Objects;

public final class DanmakuSearchDialog extends BaseBottomSheetDialog implements DanmakuAdapter.OnClickListener, DanmakuListener {

    private final DanmakuApi api = new DanmakuApi();
    private final DanmakuAdapter adapter;
    private DialogDanmakuSearchBinding binding;
    private PlayerManager player;
    private boolean keywordInitialized;

    public DanmakuSearchDialog() {
        this.adapter = new DanmakuAdapter(this);
    }

    public static DanmakuSearchDialog create() {
        return new DanmakuSearchDialog();
    }

    public void show(FragmentActivity activity) {
        FragmentManager manager = activity.getSupportFragmentManager();
        if (manager.isStateSaved()) return;
        for (Fragment fragment : manager.getFragments()) if (fragment instanceof DanmakuSearchDialog) return;
        show(manager, null);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        keywordInitialized = savedInstanceState != null && savedInstanceState.getBoolean("keywordInitialized");
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("keywordInitialized", keywordInitialized);
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return binding = DialogDanmakuSearchBinding.inflate(inflater, container, false);
    }

    @Override
    protected int getSideSheetWidth() {
        return PlaybackDialog.usesSideSheet(requireActivity()) ? PlaybackDialog.getSideSheetWidth() : 0;
    }

    @Override
    protected void initView() {
        if (requireDialog() instanceof SideSheetDialog) binding.recycler.setMaxHeight(0);
        binding.recycler.setAdapter(adapter);
        binding.recycler.setItemAnimator(null);
        binding.recycler.setHasFixedSize(false);
        binding.recycler.addItemDecoration(new SpaceItemDecoration(1, 16));
        PlaybackDialog.observe(this, this::bindPlayer);
    }

    private void bindPlayer(PlayerManager player) {
        if (this.player != null && player == null) {
            DanmakuApi.cancel();
            showResults(adapter.getItemCount() == 0);
        }
        this.player = player;
        if (player == null || keywordInitialized) return;
        binding.keyword.setText(getTitle());
        binding.keyword.setSelection(binding.keyword.length());
        keywordInitialized = true;
        Util.showKeyboard(binding.keyword);
    }

    @Override
    protected void initEvent() {
        ViewPlaybackSearchBinding searchBar = binding.searchBar;
        searchBar.searchButton.setOnClickListener(view -> search());
        searchBar.searchSource.setOnClickListener(view -> onSetting());
        searchBar.keyword.setOnEditorActionListener((view, actionId, event) -> onSearchAction(actionId));
        searchBar.episode.setOnEditorActionListener((view, actionId, event) -> onSearchAction(actionId));
    }

    private boolean onSearchAction(int actionId) {
        if (actionId != EditorInfo.IME_ACTION_SEARCH) return false;
        search();
        return true;
    }

    @Override
    public void onItemClick(Danmaku item) {
        if (!PlaybackDialog.isCurrentPlayer(this, player)) return;
        player.setDanmaku(item);
        dismiss();
    }

    private CharSequence getTitle() {
        MediaMetadata metadata = player.getMetadata();
        return metadata == null || TextUtils.isEmpty(metadata.title) ? "" : metadata.title;
    }

    private String getEpisode() {
        MediaMetadata metadata = player.getMetadata();
        return metadata == null || TextUtils.isEmpty(metadata.artist) ? "" : metadata.artist.toString().trim();
    }

    private String getKeyword() {
        return binding.keyword.getText().toString().trim();
    }

    private void onSetting() {
        Util.hideKeyboard(binding.searchBar.keyword);
        DanmakuApiDialog.show(this);
    }

    private void showProgress() {
        binding.recycler.setVisibility(GONE);
        binding.progress.setVisibility(VISIBLE);
    }

    private void showResults(boolean empty) {
        binding.progress.setVisibility(GONE);
        binding.recycler.setVisibility(empty ? GONE : VISIBLE);
        if (!empty) binding.recycler.requestFocus();
    }

    private void search() {
        if (!PlaybackDialog.isCurrentPlayer(this, player)) return;
        showProgress();
        adapter.clear();
        showProgress();
        api.search(keyword, episode, this::onSuccess, this::onError);
    }

    @Override
    public void setDanmakuApi(String url) {
        DanmakuSetting.putApiUrl(url);
        if (!TextUtils.isEmpty(DanmakuSetting.getEffectiveApiUrl())) search();
    }

    private void onSuccess(List<Danmaku> items) {
        if (!checkSearchPlayback()) return;
        adapter.addAll(items);
        showResults(items.isEmpty());
        if (items.isEmpty()) Notify.show(R.string.error_empty);
    }

    private void onError(Exception e) {
        if (!checkSearchPlayback()) return;
        showResults(true);
        Notify.show(TextUtils.isEmpty(e.getMessage()) ? ResUtil.getString(R.string.error_empty) : e.getMessage());
    }

    private boolean checkSearchPlayback() {
        if (!PlaybackDialog.isCurrentPlayer(this, player) || player.isEmpty()) return false;
        if (isCurrentPlayback()) return true;
        clearResults();
        bindSearchInputs();
        return false;
    }

    private boolean isCurrentPlayback() {
        return Objects.equals(playbackId, player.getPlaybackId());
    }

    private void clearResults() {
        api.cancel();
        adapter.clear();
        showResults(true);
    }

    @Override
    public void onDestroyView() {
        api.cancel();
        binding.recycler.setAdapter(null);
        adapter.clear();
        binding = null;
        player = null;
        DanmakuApi.cancel();
        super.onDestroyView();
    }
}
