# Add project specific ProGuard rules here.
# Minification is disabled for Phase 1, so this file is intentionally minimal.

# Keep model classes used by the RecyclerView adapter if minification is enabled later.
-keep class com.example.reclaim.model.** { *; }
