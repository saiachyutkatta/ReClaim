package com.reclaim.app.util;

public final class BuggyResponder {
    private static String lastTopic = "";
    private static String screen = "Home";

    public static void setScreen(String s) { screen = s == null ? "Home" : s; }

    private BuggyResponder() {}

    public static String respond(String q) {
        String s = q == null ? "" : q.toLowerCase().trim();
        if (s.isEmpty()) return "Please type a question and I'll help.";

        // follow-up handling
        if ((s.contains("what photo") || s.contains("which photo") || s.contains("photo should")) && lastTopic.contains("report")) {
            return "Upload a clear photo of the item. Avoid faces or personal documents. The photo helps others identify it.";
        }
        if (s.contains("how") && s.contains("long") && lastTopic.contains("report")) {
            return "Reporting takes under a minute once you have a photo and location ready.";
        }

        String answer;
        if (s.contains("lost") && s.contains("report")) { lastTopic = "report_lost"; answer = "To report a lost item: open Home, tap Report Lost, enter item name, category, description, location and date, add a photo, then submit. Reports are linked to your account."; }
        else if (s.contains("found") && s.contains("report")) { lastTopic = "report_found"; answer = "To report a found item: open Home, tap Report Found, fill item details, location, date and photo, then submit so the owner can find it."; }
        else if (s.contains("search") || s.contains("find an item") || s.contains("find something")) { lastTopic = "search"; answer = "Use the search bar on Home or Explore. Filter by Lost/Found and category. Results update as you type."; }
        else if (s.contains("contact") || s.contains("message")) { lastTopic = "contact"; answer = "Open an item detail and request a private chat. Chat unlocks after both users confirm a match."; }
        else if (s.contains("match")) { lastTopic = "match"; answer = "Potential matches compare category, name, description keywords, location and date. They are suggestions, not confirmed matches."; }
        else if (s.contains("photo") || s.contains("image") || s.contains("upload")) { lastTopic = "photo"; answer = "In the report form, tap the photo area to capture or select an image. Max 8MB. Uploads go to Cloudinary."; }
        else if (s.contains("my report") || s.contains("where") && s.contains("report")) { lastTopic = "myreports"; answer = "Open My Reports to see items you submitted and their status."; }
        else if (s.contains("safe") || s.contains("privacy") || s.contains("personal")) { lastTopic = "privacy"; answer = "Reports use a public alias; your email stays private. Only you and matched users can chat."; }
        else if (s.contains("how") && s.contains("work")) { lastTopic = "how"; answer = "ReClaim lets you report lost/found items, browse them, and get potential matches. Sign in to manage reports."; }
        else if (s.contains("login") || s.contains("sign in") || s.contains("register") || s.contains("account")) { lastTopic = "auth"; answer = "Sign in or create an account from the Profile screen or welcome popup. Guest mode allows browsing."; }
        else if (s.contains("camera")) { lastTopic = "camera"; answer = "The report form uses the device camera via FileProvider. Grant camera permission when prompted."; }
        else if (s.contains("empty") || s.contains("no items")) { lastTopic = "empty"; answer = "If no reports exist yet, you'll see an empty state. Be the first to report an item."; }
        else if (s.contains("next") || s.contains("what should i do")) {
            if (screen.equals("Home")) answer = "On Home, you can search items, browse categories, or report a lost/found item.";
            else if (screen.equals("Explore")) answer = "On Explore, search by keyword and filter by Lost/Found and category.";
            else if (screen.equals("MyReports")) answer = "On My Reports, view your submitted reports and their status.";
            else answer = "Explore reports, search, or create a new report from Home.";
            lastTopic = "next";
        }
        else { lastTopic = "general"; answer = "I can help with finding items, reporting lost/found items, uploading photos, matches, privacy, and navigation. Ask me anything about ReClaim."; }

        // screen-aware prefix
        return answer;
    }
}
