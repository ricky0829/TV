package com.fongmi.android.tv.ui.fragment;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.leanback.widget.ArrayObjectAdapter;
import androidx.leanback.widget.HorizontalGridView;
import androidx.leanback.widget.ItemBridgeAdapter;
import androidx.leanback.widget.ListRow;
import androidx.leanback.widget.ListRowPresenter;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Collect;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Style;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.databinding.FragmentTypeBinding;
import com.fongmi.android.tv.model.SiteViewModel;
import com.fongmi.android.tv.ui.activity.VideoActivity;
import com.fongmi.android.tv.ui.activity.VodActivity;
import com.fongmi.android.tv.ui.activity.WebActivity;
import com.fongmi.android.tv.ui.base.BaseFragment;
import com.fongmi.android.tv.ui.custom.CustomRowPresenter;
import com.fongmi.android.tv.ui.custom.CustomScroller;
import com.fongmi.android.tv.ui.custom.CustomSelector;
import com.fongmi.android.tv.ui.presenter.VodPresenter;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.common.collect.Lists;

import java.util.ArrayList;
import java.util.List;

public class CollectFragment extends BaseFragment implements CustomScroller.Callback, VodPresenter.OnClickListener {

    private FragmentTypeBinding mBinding;
    private ArrayObjectAdapter mAdapter;
    private ArrayObjectAdapter mLast;
    private CustomScroller mScroller;
    private SiteViewModel mViewModel;
    private Collect mCollect;
    private String mKeyword;

    public static CollectFragment newInstance(String keyword, Collect collect) {
        Bundle args = new Bundle();
        args.putString("keyword", keyword);
        CollectFragment fragment = new CollectFragment().setCollect(collect);
        fragment.setArguments(args);
        return fragment;
    }

    private String getKeyword() {
        return mKeyword = mKeyword == null ? getArguments().getString("keyword") : mKeyword;
    }

    private CollectFragment setCollect(Collect collect) {
        this.mCollect = collect;
        return this;
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return mBinding = FragmentTypeBinding.inflate(inflater, container, false);
    }

    @Override
    protected void initView() {
        setRecyclerView();
        setViewModel();
        addVideo(mCollect);
    }

    private void setRecyclerView() {
        CustomSelector selector = new CustomSelector();
        selector.addPresenter(ListRow.class, new CustomRowPresenter(16), VodPresenter.class);
        mBinding.recycler.setAdapter(new ItemBridgeAdapter(mAdapter = new ArrayObjectAdapter(selector)));
        mBinding.recycler.addOnScrollListener(mScroller = new CustomScroller(this));
        mBinding.recycler.setHeader(getActivity(), R.id.result);
        mBinding.recycler.setVerticalSpacing(ResUtil.dp2px(16));
        mBinding.recycler.setOnKeyInterceptListener(event -> event.getAction() == KeyEvent.ACTION_DOWN && event.getKeyCode() == KeyEvent.KEYCODE_DPAD_RIGHT && moveToNextRow());
    }

    /** Results sit right of the 240dp site column, minus the grid's 24dp side padding. */
    private int getAvailableWidth() {
        return ResUtil.getScreenWidth() - ResUtil.dp2px(240) - ResUtil.dp2px(48);
    }

    private int getColumn() {
        return Math.max(2, getAvailableWidth() / Math.max(1, ResUtil.dp2px(150)));
    }

    private int[] getSpec(int column) {
        int spacing = ResUtil.dp2px(16) * Math.max(0, column - 1);
        int width = Math.max(1, (getAvailableWidth() - spacing) / Math.max(1, column));
        return new int[]{width, (int) (width / Style.rect().getRatio())};
    }

    /** Right at the end of a row continues on the next row instead of leaving the grid. */
    private boolean moveToNextRow() {
        View focused = mBinding.recycler.findFocus();
        if (focused == null) return false;
        RecyclerView row = findRow(focused);
        if (row == null || row == mBinding.recycler) return false;
        View child = focused;
        while (child.getParent() != null && child.getParent() != row) child = (View) child.getParent();
        int index = row.getChildAdapterPosition(child);
        if (index < 0 || row.getAdapter() == null || index != row.getAdapter().getItemCount() - 1) return false;
        View rowView = row;
        while (rowView.getParent() != null && rowView.getParent() != mBinding.recycler) rowView = (View) rowView.getParent();
        int rowPosition = mBinding.recycler.getChildAdapterPosition(rowView);
        if (rowPosition < 0) return false;
        RecyclerView.ViewHolder holder = mBinding.recycler.findViewHolderForAdapterPosition(rowPosition + 1);
        if (holder instanceof ItemBridgeAdapter.ViewHolder bridge && bridge.getViewHolder() instanceof ListRowPresenter.ViewHolder next) {
            HorizontalGridView grid = next.getGridView();
            grid.requestFocus();
            if (grid.getAdapter() != null && grid.getAdapter().getItemCount() > 0) grid.setSelectedPosition(0);
            return true;
        }
        if (mBinding.recycler.getAdapter() == null || rowPosition + 1 >= mBinding.recycler.getAdapter().getItemCount()) return true;
        mBinding.recycler.setSelectedPosition(rowPosition + 1);
        return true;
    }

    private RecyclerView findRow(View view) {
        ViewParent parent = view.getParent();
        while (parent != null && !(parent instanceof RecyclerView)) parent = parent.getParent();
        return parent instanceof RecyclerView row ? row : null;
    }

    public boolean requestContentFocus() {
        if (mBinding == null || mBinding.recycler.getAdapter() == null || mBinding.recycler.getAdapter().getItemCount() == 0) return false;
        mBinding.recycler.requestFocus();
        return true;
    }

    public boolean moveFocusToSites() {
        View focused = mBinding.recycler.findFocus();
        if (focused == null) return false;
        ViewParent parent = focused.getParent();
        while (parent != null && !(parent instanceof RecyclerView)) parent = parent.getParent();
        if (!(parent instanceof RecyclerView row) || row == mBinding.recycler) return false;
        View child = focused;
        while (child.getParent() != null && child.getParent() != row) child = (View) child.getParent();
        if (row.getChildAdapterPosition(child) != 0) return false;
        View sites = requireActivity().findViewById(R.id.sites);
        return sites != null && sites.requestFocus();
    }

    private void setViewModel() {
        mViewModel = new ViewModelProvider(this).get(SiteViewModel.class);
        mViewModel.getAction().observe(getViewLifecycleOwner(), result -> WebActivity.handleAction(requireActivity(), result));
        mViewModel.getResult().observe(this, result -> {
            mScroller.endLoading(result);
            addVideo(result.getList());
        });
    }

    private boolean checkLastSize(List<Vod> items) {
        if (mLast == null || items.isEmpty()) return false;
        int size = getColumn() - mLast.size();
        if (size <= 0) return false;
        size = Math.min(size, items.size());
        mLast.addAll(mLast.size(), items.subList(0, size));
        addVideo(items.subList(size, items.size()));
        return true;
    }

    private void addVideo(Collect collect) {
        if (collect != null) addVideo(collect.getList());
    }

    public void addVideo(List<Vod> items) {
        if (checkLastSize(items) || getActivity() == null || getActivity().isFinishing()) return;
        int column = getColumn();
        List<ListRow> rows = new ArrayList<>();
        VodPresenter presenter = new VodPresenter(this, Style.rect(), getSpec(column));
        for (List<Vod> part : Lists.partition(items, column)) rows.add(createVideoRow(part, presenter));
        mAdapter.addAll(mAdapter.size(), rows);
    }

    private ListRow createVideoRow(List<Vod> items, VodPresenter presenter) {
        mLast = new ArrayObjectAdapter(presenter);
        mLast.addAll(0, items);
        return new ListRow(mLast);
    }

    @Override
    public void onItemClick(Vod item) {
        if (item.isAction()) {
            mViewModel.action(item.getSiteKey(), item.getAction());
            return;
        }
        requireActivity().setResult(Activity.RESULT_OK);
        if (item.isFolder()) VodActivity.start(requireActivity(), item.getSiteKey(), Result.folder(item));
        else VideoActivity.collect(requireActivity(), item.getSiteKey(), item.getId(), item.getName(), item.getPic());
    }

    @Override
    public boolean onLongClick(Vod item) {
        return false;
    }

    @Override
    public boolean onLoadMore(String page) {
        if (mCollect == null || "all".equals(mCollect.getSite().getKey())) return false;
        mViewModel.searchContent(mCollect.getSite(), getKeyword(), false, page);
        return true;
    }

    @Override
    public void setUserVisibleHint(boolean isVisibleToUser) {
        super.setUserVisibleHint(isVisibleToUser);
        if (mBinding != null && !isVisibleToUser) mBinding.recycler.moveToTop();
    }
}
