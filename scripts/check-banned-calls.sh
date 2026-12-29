#!/usr/bin/env bash
# Searches the simulation for calls that would make the same world come out differently (spec 11.1) and for Android code (9.2).
# Usage: scripts/check-banned-calls.sh [folder]     Default: core/src/main. Exit code 1 if anything is found.
# It reads comments too: put it in other words there.
# A line may walk minds or trust unsorted if the result cannot depend on the order: end it with `// order-free: <reason>`.
set -uo pipefail

folder=${1:-"$(cd "$(dirname "$0")/.." && pwd)/core/src/main"}
if [ ! -d "$folder" ]; then
  echo "No such folder: $folder" >&2
  exit 2
fi
found=0

# ban <what to use instead> <pattern> [pattern of lines that are fine]
ban() {
  local hits
  hits=$(grep -rnE --include='*.kt' --include='*.java' -- "$2" "$folder")
  if [ -n "${3:-}" ]; then hits=$(grep -vE -- "$3" <<<"$hits"); fi
  [ -z "$hits" ] && return
  found=1
  while IFS= read -r hit; do
    echo "$hit"
    if [ -n "${GITHUB_ACTIONS:-}" ]; then
      echo "::error file=$(cut -d: -f1 <<<"$hit"),line=$(cut -d: -f2 <<<"$hit")::Banned call in :core. $1"
    fi
  done <<<"$hits"
  echo "  -> $1"
}

maths='sin|cos|tan|asin|acos|atan|atan2|sinh|cosh|tanh|asinh|acosh|atanh|exp|expm1|ln|ln1p|log|log1p|log2|log10|pow|cbrt|hypot'

ban "Random numbers come from the simulation's Rng: ctx.rng(stream)." \
  'kotlin\.random|java\.util\.(\*|Random|SplittableRandom|UUID|concurrent)|java\.security|Math\.random|\b(Secure|Splittable|ThreadLocal)Random\b|\bRandom[.(]|\bUUID\b|\brandom(OrNull)?\(|\bshuffled?\('
ban "The simulation has no clock: use the tick." \
  'currentTimeMillis|nanoTime|java\.time|kotlin\.time|kotlin\.system|java\.util\.(Date|Calendar|Timer)|\bTimeSource\b|\bmeasure(NanoTime|TimeMillis|Time|TimedValue)\b'
ban "The simulation has one thread." \
  '\bThread\b|\bthread ?[({]|\bExecutors?\b|kotlinx\.coroutines|\bCompletableFuture\b|\bForkJoinPool\b|parallelStream|\.parallel\('
ban "Use StrictMath, which gives the same result on every device." \
  "kotlin\.math\.(($maths)\b|\*)|(^|[^A-Za-z])Math\.($maths)\b"
ban "The order of a hash table is not fixed: use a list, an array, or mutableMapOf, which keeps the order of adding." \
  '\b(HashMap|HashSet|hashMapOf|hashSetOf|toHashSet|Hashtable|IdentityHashMap|WeakHashMap)\b' '/contracts/(SimState|Settlement)\.kt:'
ban "Go through minds and trust in the order of the sorted ids." \
  '\b(minds|trust)\.(keys|values|entries|iterator|(all|any|as|count|each|filter|find|first|flat|fold|forEach|map|max|min|none|on|partition|reduce|sum|to)[A-Za-z]*[ ({])|\bin ([a-zA-Z]+\.)*(minds|trust)\b *[){]' '\.(sorted|toSorted)[A-Za-z]* ?[({]|// order-free: [^ ]'
ban ":core has no Android code." \
  '^[[:space:]]*import (android|androidx|com\.google\.android|dalvik)\.|[^A-Za-z.](android|androidx)\.[a-z]+\.'

[ "$found" -eq 0 ] && echo "No banned calls in $folder"
exit "$found"
