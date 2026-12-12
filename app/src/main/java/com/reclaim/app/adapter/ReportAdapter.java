package com.reclaim.app.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.reclaim.app.R;
import com.reclaim.app.model.ItemReport;
import com.reclaim.app.util.ItemImageLoader;
import com.reclaim.app.util.ReportStyler;
import com.reclaim.app.util.UiAnimations;

import java.util.ArrayList;
import java.util.List;

/**
 * Renders {@link ItemReport} rows as polished, photo-forward cards with
 * category-matched fallback illustrations and tactile press feedback.
 */
public class ReportAdapter extends RecyclerView.Adapter<ReportAdapter.ReportViewHolder> {

    /** Tap callback so the host screen decides where a report opens. */
    public interface OnReportClickListener {
        void onReportClick(@NonNull ItemReport report);
    }

    private final List<ItemReport> reports = new ArrayList<>();
    private final OnReportClickListener clickListener;
    private boolean sampleBadgeVisible;
    private int lastAnimatedPosition = -1;

    public ReportAdapter(@NonNull OnReportClickListener clickListener) {
        this.clickListener = clickListener;
    }

    public void submit(@NonNull List<ItemReport> newReports) {
        reports.clear();
        reports.addAll(newReports);
        lastAnimatedPosition = -1;
        notifyDataSetChanged();
    }

    /** Shows the "Sample" badge on every card when enabled. */
    public void setSampleBadgeVisible(boolean visible) {
        sampleBadgeVisible = visible;
    }

    @NonNull
    @Override
    public ReportViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_report, parent, false);
        return new ReportViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ReportViewHolder holder, int position) {
        holder.bind(reports.get(position), sampleBadgeVisible, clickListener);
        UiAnimations.animateCardEntrance(holder.itemView, position, lastAnimatedPosition);
        if (position > lastAnimatedPosition) {
            lastAnimatedPosition = position;
        }
    }

    @Override
    public int getItemCount() {
        return reports.size();
    }

    static class ReportViewHolder extends RecyclerView.ViewHolder {

        private final View thumbTile;
        private final ImageView thumb;
        private final TextView name;
        private final TextView status;
        private final TextView category;
        private final TextView location;
        private final TextView date;
        private final TextView badge;

        ReportViewHolder(@NonNull View itemView) {
            super(itemView);
            thumbTile = itemView.findViewById(R.id.thumb_tile);
            thumb = itemView.findViewById(R.id.img_thumb);
            name = itemView.findViewById(R.id.tv_name);
            status = itemView.findViewById(R.id.tv_status);
            category = itemView.findViewById(R.id.tv_category);
            location = itemView.findViewById(R.id.tv_location);
            date = itemView.findViewById(R.id.tv_date);
            badge = itemView.findViewById(R.id.tv_badge);
        }

        void bind(@NonNull final ItemReport report,
                  boolean sampleBadgeVisible,
                  @NonNull final OnReportClickListener clickListener) {

            name.setText(report.getName());
            location.setText(report.getLocation());
            date.setText(report.getDateLabel());
            if (category != null) {
                category.setText(report.getCategory());
            }

            int fallbackIllustration = ReportStyler.illustrationFor(
                    report.getCategory(), report.getIllustrationRes());
            ItemImageLoader.loadThumbnail(itemView.getContext(), thumb,
                    report.getImageUrl(), fallbackIllustration);

            ReportStyler.applyStatusPill(itemView.getContext(), status, report.getStatus());
            ReportStyler.applyThumbnailTile(itemView.getContext(), thumbTile,
                    report.getTileColorRes());

            badge.setVisibility(sampleBadgeVisible && report.isSample()
                    ? View.VISIBLE
                    : View.GONE);

            itemView.setContentDescription(report.getName()
                    + ", " + ReportStyler.statusLabel(itemView.getContext(), report.getStatus())
                    + ", " + report.getCategory()
                    + ", " + report.getLocation()
                    + ", " + report.getDateLabel());

            itemView.setOnClickListener(v -> clickListener.onReportClick(report));
            UiAnimations.applyPressFeedback(itemView, 0.98f);
        }
    }
}
