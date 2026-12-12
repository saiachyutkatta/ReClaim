#!/usr/bin/env bash
# End-to-end smoke test for the ReClaim app on a booted emulator.
export MSYS_NO_PATHCONV=1
SDK="$HOME/AppData/Local/Android/Sdk"
ADB="$SDK/platform-tools/adb.exe"
PKG="com.example.reclaim"
DUMP=/sdcard/d.xml

dump() { "$ADB" shell uiautomator dump "$DUMP" >/dev/null 2>&1; "$ADB" shell cat "$DUMP" 2>/dev/null | tr -d '\r'; }
texts() { dump | tr '>' '\n' | grep -oE 'text="[^"]+"' | sed 's/text="//;s/"$//'; }
joined() { texts | tr '\n' '|'; }

# Close the soft keyboard so it does not cover the content we want to inspect.
hide_ime() {
  "$ADB" shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
}

tap_id() {
  local b
  b=$(dump | tr '>' '\n' | grep "resource-id=\"$PKG:id/$1\"" | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | head -1 | grep -oE '[0-9]+' | tr '\n' ' ')
  set -- $b
  if [ -z "$1" ]; then echo "  !! NOT FOUND id=$1"; return 1; fi
  local x=$(( ($1+$3)/2 )) y=$(( ($2+$4)/2 ))
  echo "  tap id=$1 @ $x,$y"
  "$ADB" shell input tap "$x" "$y"; sleep 2
}

tap_text() {
  local nth="${2:-1}" b
  b=$(dump | tr '>' '\n' | grep "text=\"$1\"" | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | sed -n "${nth}p" | grep -oE '[0-9]+' | tr '\n' ' ')
  set -- $b
  if [ -z "$1" ]; then echo "  !! NOT FOUND text=$1 (n=$nth)"; return 1; fi
  local x=$(( ($1+$3)/2 )) y=$(( ($2+$4)/2 ))
  echo "  tap text=$1 @ $x,$y"
  "$ADB" shell input tap "$x" "$y"; sleep 2
}

scroll_down() { "$ADB" shell input swipe 540 1600 540 800 300; sleep 2; }

PASS=0; FAIL=0
check() {
  if joined | grep -qiF -- "$2"; then echo "  PASS: $1"; PASS=$((PASS+1));
  else echo "  FAIL: $1  (missing '$2')"; FAIL=$((FAIL+1)); fi
}
check_absent() {
  if joined | grep -qiF -- "$2"; then echo "  FAIL: $1  (unexpected '$2')"; FAIL=$((FAIL+1));
  else echo "  PASS: $1"; PASS=$((PASS+1)); fi
}
focuswin() { "$ADB" shell dumpsys window 2>/dev/null | grep "mCurrentFocus" | tr -d '\r' | sed 's/.*u0 //'; }

echo "=== INSTALL & LAUNCH ==="
"$ADB" install -r app/build/outputs/apk/debug/app-debug.apk 2>&1 | tail -1
"$ADB" logcat -c
"$ADB" shell am force-stop "$PKG"
"$ADB" shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1
sleep 6

echo
echo "=== 1. HOME RENDERS ==="
check "wordmark"              "ReClaim"
check "tagline"               "Every lost item has a way back."
check "hero headline"         "Let's bring it home."
check "Report Lost action"    "Report Lost"
check "Report Found action"   "Report Found"
check "search hint"           "Search items or locations"
check "community section"     "Community reports"
check "filter chips"          "All"
check "demo item: wallet"     "Black leather wallet"
check "demo item: bottle"     "Blue water bottle"
check "demo item: earbuds"    "Wireless earbuds case"
check "bottom navigation"     "My Reports"

echo
echo "=== 2. HOME STATUS CHIP FILTER ==="
tap_id home_chip_lost
check "lost filter keeps lost item"  "Black leather wallet"
check_absent "lost filter drops found item" "Blue water bottle"
tap_id home_chip_found
check "found filter keeps found item" "Blue water bottle"
check_absent "found filter drops lost item" "Black leather wallet"
tap_id home_chip_all
check "all filter restores"     "Wireless earbuds case"

echo
echo "=== 3. HOME SEARCH FILTERS THE FEED ==="
tap_id home_search_input
"$ADB" shell input text "bottle"; sleep 3
hide_ime
echo "  list now: $(joined)"
check "query narrows to match"      "Blue water bottle"
check_absent "query hides non-match" "Black leather wallet"
echo "  -- clearing via back press (fragment handles it) --"
tap_id home_search_input
sleep 1
check_absent "still filtered before clear" "Black leather wallet"

echo
echo "=== 4. EXPLORE TAB ==="
tap_id nav_explore
check "explore title"    "Browse every lost and found report"
check "result count"     "6 reports"
check "category chips"   "Accessories"
check "status chips"     "Lost"

echo
echo "=== 5. EXPLORE SEARCH ==="
tap_id explore_search_input
"$ADB" shell input text "bottle"; sleep 3
hide_ime
echo "  list now: $(joined)"
check "search narrows to match" "Blue water bottle"
check "count updates to 1"      "1 report"
check_absent "search hides others" "Wireless earbuds case"

echo
echo "=== 6. EXPLORE CATEGORY + EMPTY STATE ==="
tap_id nav_explore
tap_id explore_clear_query 2>/dev/null || true
tap_text "Found"
tap_text "Accessories"
echo "  list now: $(joined)"
check "empty state shown"      "Nothing matches yet"
check "clear filters offered"  "Clear filters"
tap_id explore_clear_filters
check "clear filters restores" "6 reports"

echo
echo "=== 7. ITEM DETAIL PREVIEW ==="
tap_text "Blue water bottle"
sleep 2
echo "  focus: $(focuswin)"
check "detail screen opened"  "Report preview"
check "detail shows item"     "Blue water bottle"
check "detail shows location" "Block B"
check "detail shows category" "Essentials"
check "demo preview notice"   "not a real community post"
"$ADB" shell input keyevent KEYCODE_BACK; sleep 2
echo "  focus after back: $(focuswin)"

echo
echo "=== 8. MY REPORTS ==="
tap_id nav_my_reports
check "phase 2 explanation" "Report management is coming in Phase 2"
check "sample section label" "Sample demonstration reports"
check "sample badge on card" "Sample"
check "not-yours notice"     "were not created by you"
scroll_down
check "future placeholder"   "No personal reports yet"
check "create report action" "Create a report"
tap_id my_reports_create_cta
sleep 2
check "create explains Phase 2" "Coming in Phase 2"
hide_ime
echo "  focus: $(focuswin)"

echo
echo "=== 9. PROFILE ==="
tap_id nav_profile
check "profile title"     "Profile"
check "guest placeholder" "Guest user"
check "no accounts notice" "Accounts arrive in a later phase"
check "row: account"      "Account settings"
check "row: privacy"      "Privacy"
scroll_down
check "row: help"         "Help & support"
check "row: about"        "About ReClaim"
tap_text "About ReClaim"
sleep 2
check "about dialog opens" "Every lost item has a way back."
hide_ime

echo
echo "=== 10. REPORT LOST / FOUND ARE HONEST ==="
tap_id nav_home
tap_id btn_report_lost
sleep 2
check "lost dialog explains Phase 2" "Coming in Phase 2"
check "lost dialog says nothing submitted" "nothing has been submitted"
hide_ime
tap_id btn_report_found
sleep 2
check "found dialog explains Phase 2" "Coming in Phase 2"
check "found dialog says nothing submitted" "nothing has been submitted"
hide_ime

echo
echo "=== 11. BACK NAVIGATION ==="
tap_id nav_profile
"$ADB" shell input keyevent KEYCODE_BACK; sleep 2
check "back from a tab returns Home" "Let's bring it home."

echo
echo "=== 12. CRASH CHECK ==="
if "$ADB" logcat -d -v brief 2>/dev/null | grep -qE "FATAL EXCEPTION"; then
  echo "  FAIL: crash detected"; FAIL=$((FAIL+1))
  "$ADB" logcat -d -v brief 2>/dev/null | grep -A 25 "FATAL EXCEPTION" | head -35
else
  echo "  PASS: no fatal exceptions"; PASS=$((PASS+1))
fi
echo "  process alive: $("$ADB" shell pidof "$PKG" | tr -d '\r')"
echo
echo "===== RESULT: $PASS passed, $FAIL failed ====="
