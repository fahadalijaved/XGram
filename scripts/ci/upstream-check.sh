#!/usr/bin/env bash
# Weekly: what Telegram X (TGX-Android/Telegram-X) and its TDLib builds (TGX-Android/tdlib) have that XGram hasn't
# reviewed yet, from the markers in .github/upstream-sync.txt, and new Material 3 and Compose versions. If anything is new, the bot messages the owner.
# Nothing is merged: XGram takes upstream commits one by one (cherry-pick -x), and TDLib upgrades need code changes.
#
# Env: GH_TOKEN (gh api), XGRAM_BOT_TOKEN and XGRAM_OWNER_CHAT_ID (the message; without them it only logs).
set -euo pipefail
# shellcheck source=lib.sh
. "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

cd "$XGRAM_ROOT"
markers=.github/upstream-sync.txt
[[ -f "$markers" ]] || die "$markers is missing."
tgx_mark=$(awk '$1 == "telegram-x" {print $2}' "$markers")
td_mark=$(awk '$1 == "tdlib" {print $2}' "$markers")
[[ -n "$tgx_mark" && -n "$td_mark" ]] || die "$markers needs a telegram-x and a tdlib line."

# Commits on upstream main after the marker: the count and the newest subjects
report() {
  local repo=$1 mark=$2 max=$3
  local json
  json=$(gh api "repos/$repo/compare/$mark...main") || { warn "Could not compare $repo from $mark."; return 1; }
  local count
  count=$(jq -r '.ahead_by' <<< "$json")
  if [[ "$count" == "0" ]]; then
    return 0
  fi
  printf '%s\n' "$count"
  jq -r --argjson max "$max" '.commits | reverse | .[:$max][] | "- " + (.commit.message | split("\n")[0]) + " (" + .sha[0:8] + ")"' <<< "$json"
}

tgx=$(report TGX-Android/Telegram-X "$tgx_mark" 15 || true)
td=$(report TGX-Android/tdlib "$td_mark" 5 || true)

# Other Telegram clients XGram takes ideas from ("fork <owner/repo> <newest release tag reviewed>" lines):
# their releases after the marker, with the start of each changelog
fork_releases() {
  local repo=$1 mark=$2
  local json
  json=$(gh api "repos/$repo/releases?per_page=10") || { warn "Could not list the releases of $repo."; return 1; }
  jq -r --arg mark "$mark" '
    (map(.tag_name) | index($mark)) as $i
    | (if $i == null then .[:3] else .[:$i] end)
    | reverse[]
    | "• " + (.name // .tag_name) + " (" + .tag_name + ")\n"
      + ((.body // "") | gsub("\r"; "") | split("\n") | map(select(test("^\\s*$") | not)) | .[:12] | join("\n") | .[0:700])
  ' <<< "$json"
}

forks=""
while read -r kind repo mark; do
  [[ "$kind" == "fork" && -n "$repo" && -n "$mark" ]] || continue
  new=$(fork_releases "$repo" "$mark" || true)
  if [[ -n "$new" ]]; then
    forks+=$'\n\n'"$repo: new since $mark"$'\n'"$new"
  fi
done < "$markers"

# Material 3 Expressive and Compose ("maven <group:artifact> <newest version reviewed>" lines): the versions Google
# published after the marker, alphas too, with the page that says what is in them
maven_versions() {
  local name=$1 mark=$2
  local group=${name%%:*} artifact=${name##*:}
  local xml
  xml=$(curl -fsS --max-time 30 "https://dl.google.com/android/maven2/${group//.//}/$artifact/maven-metadata.xml") || { warn "Could not list the versions of $name."; return 1; }
  grep -oE '<version>[^<]+' <<< "$xml" | sed 's/<version>//' | awk -v mark="$mark" '
    { all[NR] = $0; if ($0 == mark) at = NR }
    END { for (i = (at ? at + 1 : (NR > 3 ? NR - 2 : 1)); i <= NR; i++) printf "%s%s", (n++ ? ", " : ""), all[i] }'
}

# Google's colour code XGram has a copy of ("code <owner/repo> <folder> <newest commit reviewed>" lines)
code_commits() {
  local repo=$1 path=$2 mark=$3
  local json
  json=$(gh api "repos/$repo/commits?path=$path&per_page=30") || { warn "Could not list the commits of $repo."; return 1; }
  jq -r --arg mark "$mark" '
    (map(.sha | startswith($mark)) | index(true)) as $i
    | (if $i == null then . else .[:$i] end)
    | if length == 0 then empty else "\(length) new commits, the newest of " + .[0].commit.committer.date[:10] end
  ' <<< "$json"
}

material=""
while read -r kind name mark extra; do
  if [[ "$kind" == "maven" && -n "$mark" ]]; then
    new=$(maven_versions "$name" "$mark" || true)
    [[ -z "$new" ]] || material+=$'\n'"- $name: $new (XGram has seen $mark)"
  elif [[ "$kind" == "code" && -n "$extra" ]]; then
    new=$(code_commits "$name" "$mark" "$extra" || true)
    [[ -z "$new" ]] || material+=$'\n'"- $name: $new"
  fi
done < "$markers"

if [[ -z "$tgx" && -z "$td" && -z "$forks" && -z "$material" ]]; then
  log "Nothing new in Telegram X, TDLib, the tracked clients or Material 3 since the last check."
  exit 0
fi

text="XGram weekly upstream check"
if [[ -n "$tgx" ]]; then
  tgx_count=$(head -n 1 <<< "$tgx")
  text+=$'\n\n'"Telegram X: $tgx_count new commits since the last sync. Newest:"$'\n'"$(tail -n +2 <<< "$tgx")"
  if (( tgx_count > 15 )); then
    text+=$'\n'"…and $((tgx_count - 15)) more."
  fi
fi
if [[ -n "$td" ]]; then
  td_count=$(head -n 1 <<< "$td")
  text+=$'\n\n'"TDLib builds: $td_count new commits:"$'\n'"$(tail -n +2 <<< "$td")"
fi
if [[ -n "$forks" ]]; then
  text+=$'\n\n'"Other clients (ideas to take, nothing is copied by itself):$forks"
fi
if [[ -n "$material" ]]; then
  text+=$'\n\n'"Material 3 Expressive and Compose (new versions to bring over):$material"
fi
text+=$'\n\n'"Nothing was merged. Ask Claude to \"sync upstream\" to review and take them in."
printf '%s\n' "$text"

if [[ -z "${XGRAM_BOT_TOKEN:-}" || -z "${XGRAM_OWNER_CHAT_ID:-}" ]]; then
  warn "XGRAM_BOT_TOKEN or XGRAM_OWNER_CHAT_ID is not set: not sending the message."
  exit 0
fi
# Telegram messages stop at 4096 characters
curl -fsS -o /dev/null "https://api.telegram.org/bot${XGRAM_BOT_TOKEN}/sendMessage" \
  --data-urlencode "chat_id=${XGRAM_OWNER_CHAT_ID}" \
  --data-urlencode "text=${text:0:4000}" \
  --data-urlencode "disable_web_page_preview=true" || die "The bot could not send the message."
log "Sent the report to the owner."
