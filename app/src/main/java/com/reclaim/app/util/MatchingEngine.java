package com.reclaim.app.util;

import com.reclaim.app.model.ItemReport;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Rule-based matcher pairing LOST reports with FOUND reports.
 * Scores by category, name tokens, location tokens and date proximity.
 */
public final class MatchingEngine {

    public static final class Match {
        public final ItemReport lost;
        public final ItemReport found;
        public final int score; // 0..100
        public final List<String> reasons;

        public Match(ItemReport lost, ItemReport found, int score, List<String> reasons) {
            this.lost = lost;
            this.found = found;
            this.score = score;
            this.reasons = reasons;
        }
    }

    private MatchingEngine() {}

    public static List<Match> findMatches(List<ItemReport> reports, int limit) {
        List<ItemReport> lost = new ArrayList<>();
        List<ItemReport> found = new ArrayList<>();
        for (ItemReport r : reports) {
            if (r.isLost()) lost.add(r); else found.add(r);
        }
        List<Match> results = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ItemReport l : lost) {
            for (ItemReport f : found) {
                if (l.getId().equals(f.getId())) continue;
                int score = score(l, f);
                if (score < 40) continue;
                String key = l.getId() + "|" + f.getId();
                if (seen.contains(key)) continue;
                seen.add(key);
                results.add(new Match(l, f, score, reasons(l, f)));
            }
        }
        Collections.sort(results, (a, b) -> Integer.compare(b.score, a.score));
        if (results.size() > limit) {
            return new ArrayList<>(results.subList(0, limit));
        }
        return results;
    }

    private static int score(ItemReport l, ItemReport f) {
        int s = 0;
        if (l.getCategory().equalsIgnoreCase(f.getCategory())) s += 30;
        Set<String> lTokens = tokens(l.getName() + " " + l.getDescription());
        Set<String> fTokens = tokens(f.getName() + " " + f.getDescription());
        int overlap = 0;
        for (String t : lTokens) if (fTokens.contains(t)) overlap++;
        s += Math.min(30, overlap * 10);
        Set<String> lLoc = tokens(l.getLocation());
        Set<String> fLoc = tokens(f.getLocation());
        int locOverlap = 0;
        for (String t : lLoc) if (fLoc.contains(t)) locOverlap++;
        s += Math.min(20, locOverlap * 10);
        long diff = Math.abs(l.getReportDateMillis() - f.getReportDateMillis());
        if (diff <= 7L * 24 * 60 * 60 * 1000) s += 20;
        else if (diff <= 30L * 24 * 60 * 60 * 1000) s += 10;
        return Math.min(100, s);
    }

    private static List<String> reasons(ItemReport l, ItemReport f) {
        List<String> r = new ArrayList<>();
        if (l.getCategory().equalsIgnoreCase(f.getCategory())) r.add("Same category");
        Set<String> overlap = new HashSet<>(tokens(l.getName() + " " + l.getDescription()));
        overlap.retainAll(tokens(f.getName() + " " + f.getDescription()));
        if (!overlap.isEmpty()) r.add("Shared keywords: " + String.join(", ", overlap));
        Set<String> loc = new HashSet<>(tokens(l.getLocation()));
        loc.retainAll(tokens(f.getLocation()));
        if (!loc.isEmpty()) r.add("Nearby location");
        long diff = Math.abs(l.getReportDateMillis() - f.getReportDateMillis());
        if (diff <= 7L * 24 * 60 * 60 * 1000) r.add("Recent date proximity");
        if (r.isEmpty()) r.add("Possible item match");
        return r;
    }

    private static Set<String> tokens(String text) {
        Set<String> set = new HashSet<>();
        if (text == null) return set;
        for (String w : text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (w.length() >= 3) set.add(w);
        }
        return set;
    }
}
