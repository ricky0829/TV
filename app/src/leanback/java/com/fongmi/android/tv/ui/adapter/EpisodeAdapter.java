package com.fongmi.android.tv.ui.adapter;

import android.graphics.Paint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.databinding.AdapterEpisodeBinding;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.textview.MaterialTextView;

import java.util.ArrayList;
import java.util.List;

public class EpisodeAdapter extends RecyclerView.Adapter<EpisodeAdapter.ViewHolder> {

    public static final int ADAPTIVE_SPAN_COUNT = 1000;

    private static final int MIN_CELL_WIDTH_DP = 120;
    private static final int CELL_PADDING_DP = 16;
    private static final int GRID_SPACING_DP = 8;
    private static final int TEXT_SIZE_SP = 16;

    private final OnClickListener mListener;
    private final List<Episode> mItems;
    private final int maxWidth;
    private final Paint mTextPaint;
    private int spanCount;
    private int nextFocusDown;
    private int nextFocusUp;

    private int adaptiveSpanCount;
    private int adaptiveWidth;
    private int adaptiveMinWidth;
    private int adaptiveMaxWidth;
    private int adaptiveSpacing;
    private int[] spanSizes;
    private int[] rowIndexes;
    private int rowCount;

    public EpisodeAdapter(OnClickListener listener) {
        mListener = listener;
        mItems = new ArrayList<>();
        maxWidth = ResUtil.getScreenWidth() - ResUtil.dp2px(48);
        mTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mTextPaint.setTextSize(ResUtil.sp2px(TEXT_SIZE_SP));
    }

    public EpisodeAdapter grid(int spanCount) {
        this.spanCount = spanCount;
        return this;
    }

    public EpisodeAdapter adaptive(int spanCount, int availableWidth) {
        adaptiveSpanCount = spanCount;
        adaptiveWidth = Math.max(1, availableWidth);
        adaptiveSpacing = ResUtil.dp2px(GRID_SPACING_DP);
        adaptiveMinWidth = ResUtil.dp2px(MIN_CELL_WIDTH_DP) + adaptiveSpacing;
        adaptiveMaxWidth = Math.max(adaptiveMinWidth, adaptiveWidth / 5);
        computeSpans();
        return this;
    }

    private void computeSpans() {
        if (adaptiveSpanCount <= 0) return;
        int size = mItems.size();
        spanSizes = new int[size];
        rowIndexes = new int[size];
        int maxSpan = Math.max(1, adaptiveSpanCount / 5);
        int row = 0;
        int used = 0;
        for (int i = 0; i < size; i++) {
            Episode item = mItems.get(i);
            String text = item.getDesc().concat(item.getDisplayName());
            int width = (int) Math.ceil(mTextPaint.measureText(text)) + ResUtil.dp2px(CELL_PADDING_DP) + adaptiveSpacing;
            width = Math.clamp(width, adaptiveMinWidth, adaptiveMaxWidth);
            int span = Math.min(maxSpan, Math.max(1, (int) ((long) width * adaptiveSpanCount / adaptiveWidth)));
            if (i > 0 && used + span > adaptiveSpanCount) {
                row++;
                used = 0;
            }
            rowIndexes[i] = row;
            spanSizes[i] = span;
            used += span;
        }
        rowCount = size == 0 ? 0 : row + 1;
    }

    public int getSpanSize(int position) {
        if (spanSizes == null || position < 0 || position >= spanSizes.length) return 1;
        return spanSizes[position];
    }

    public void addAll(List<Episode> items) {
        mItems.clear();
        mItems.addAll(items);
        computeSpans();
        notifyDataSetChanged();
    }

    public void clear() {
        mItems.clear();
        spanSizes = null;
        rowIndexes = null;
        rowCount = 0;
        notifyDataSetChanged();
    }

    public List<Episode> getItems() {
        return new ArrayList<>(mItems);
    }

    public int getPosition() {
        for (int i = 0; i < mItems.size(); i++) if (mItems.get(i).isSelected()) return i;
        return 0;
    }

    public Episode getActivated() {
        return mItems.isEmpty() ? new Episode() : mItems.get(getPosition());
    }

    public Episode getNext() {
        int current = getPosition();
        int max = getItemCount() - 1;
        current = ++current > max ? max : current;
        return mItems.get(current);
    }

    public Episode getPrev() {
        int current = getPosition();
        current = --current < 0 ? 0 : current;
        return mItems.get(current);
    }

    public void setNextFocusDown(int nextFocusDown) {
        this.nextFocusDown = nextFocusDown;
        notifyDataSetChanged();
    }

    public void setNextFocusUp(int nextFocusUp) {
        this.nextFocusUp = nextFocusUp;
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (adaptiveSpanCount > 0 || spanCount > 0) return new ViewHolder((MaterialTextView) LayoutInflater.from(parent.getContext()).inflate(R.layout.adapter_episode_grid, parent, false));
        return new ViewHolder(AdapterEpisodeBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false).getRoot());
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Episode item = mItems.get(position);
        if (adaptiveSpanCount > 0) {
            int row = rowIndexes != null && position < rowIndexes.length ? rowIndexes[position] : 0;
            holder.text.setMaxWidth(Integer.MAX_VALUE);
            holder.text.setSingleLine(false);
            holder.text.setMaxLines(Integer.MAX_VALUE);
            holder.text.setEllipsize(null);
            holder.text.setNextFocusUpId(row == 0 ? nextFocusUp : View.NO_ID);
            holder.text.setNextFocusDownId(row == rowCount - 1 ? nextFocusDown : View.NO_ID);
        } else {
            holder.text.setMaxWidth(maxWidth);
            holder.text.setNextFocusUpId(spanCount > 0 && position >= spanCount ? View.NO_ID : nextFocusUp);
            holder.text.setNextFocusDownId(spanCount > 0 && position + spanCount < mItems.size() ? View.NO_ID : nextFocusDown);
        }
        holder.text.setSelected(item.isSelected());
        holder.text.setText(item.getDesc().concat(item.getDisplayName()));
        holder.text.setOnClickListener(v -> mListener.onItemClick(item));
        holder.text.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) mListener.onItemFocus(item, v);
        });
    }

    public interface OnClickListener {

        void onItemClick(Episode item);

        default void onItemFocus(Episode item, View view) {
        }
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {

        private final MaterialTextView text;

        ViewHolder(@NonNull MaterialTextView text) {
            super(text);
            this.text = text;
        }
    }
}
