#!/usr/bin/env bash
# Plants banned calls, one at a time, and checks that check-banned-calls.sh finds each and lets harmless lines through.
set -uo pipefail

check="$(cd "$(dirname "$0")" && pwd)/check-banned-calls.sh"
folder=$(mktemp -d)
trap 'rm -rf "$folder"' EXIT
unset GITHUB_ACTIONS # planted calls are no errors of the project
failed=0

search() {
  printf 'package game.perpetual.core.world\n\n%s\n' "$1" >"$folder/Planted.kt"
  bash "$check" "$folder" >"$folder/output"
}

while IFS= read -r line; do
  [ -z "$line" ] && continue
  search "$line"
  [ $? -eq 1 ] && grep -qF -- "$line" "$folder/output" || { echo "NOT FOUND: $line"; failed=1; }
done <<'PLANTED'
import kotlin.random.Random
val x = kotlin.random.Random.nextInt()
val x = Random.nextFloat()
val x = Random(1)
import java.util.Random
import java.util.*
import java.util.concurrent.ThreadLocalRandom
val x = Math.random()
val x = tiles.random()
val x = (1..6).random()
val x = tiles.randomOrNull()
val x = with(tiles) { random() }
fun List<Int>.pick() = randomOrNull()
val x = tiles.shuffled()
java.util.Collections.shuffle(tiles)
val x = java.util.UUID.randomUUID()
val x = System.currentTimeMillis()
val x = System.nanoTime()
import java.time.Instant
import kotlin.time.measureTime
import kotlin.system.measureNanoTime
val x = java.util.Date()
Thread { step() }.start()
import kotlin.concurrent.thread; val x = thread { step() }
import kotlinx.coroutines.launch
tiles.parallelStream()
import kotlin.math.sin
import kotlin.math.pow
import kotlin.math.*
val x = Math.exp(1.0)
val x = kotlin.math.ln(2.0)
val x = HashMap<Int, Int>()
val x = hashSetOf<Int>()
val x = tiles.toHashSet()
for ((id, mind) in state.minds) remember(id)
state.minds.forEach { (id, mind) -> remember(id) }
val x = s.minds.values.sumOf { it.memories.size }
s.minds.onEach { (id, mind) -> remember(id) }
val x = s.minds.maxOfOrNull { it.key }
val x = s.minds.asIterable()
val x = s.minds.toList()
for ((id, trust) in settlement.trust) weigh(id)
for ((id, mind) in state.minds) remember(id) // order free
for ((id, mind) in state.minds) remember(id) // not sorted, on purpose
for ((id, mind) in state.minds) remember(id) // order-free:
val x = state.minds.values.shuffled() // order-free: not for this rule
val x = home.trust.values.sum()
import android.util.Log
val x = androidx.core.math.MathUtils.clamp(1, 2, 3)
PLANTED

while IFS= read -r line; do
  [ -z "$line" ] && continue
  search "$line" || { echo "WRONGLY FOUND: $line"; cat "$folder/output"; failed=1; }
done <<'HARMLESS'
import game.perpetual.core.contracts.Rng
import kotlin.math.abs
import kotlin.math.sqrt
val x = StrictMath.exp(1.0)
val x = Math.floorMod(3, 2)
val x = ctx.rng(Stream.NATURE).chance(0.5f)
val x = mutableMapOf<Int, Int>()
val x = LinkedHashMap<Int, Int>()
val mind = state.minds[id]
for (id in state.minds.keys.sorted()) remember(id)
for ((id, mind) in state.minds.toSortedMap()) remember(id)
for ((id, mind) in state.minds) bySlot[slotOf(id)] = mind // order-free: each mind is stored by its slot
val x = if (state.minds.isEmpty()) state.minds.size else state.minds.getValue(id).bonds.size
state.minds.remove(id)
val x = settlement.trust[other] ?: 0f
for (id in settlement.trust.keys.sorted()) weigh(id)
val mind = state.minds.getOrPut(id) { newMind() }
val genes = randomGenes(rng)
val seen = tiles.toSet()
val exponent = random.next()
HARMLESS

bash "$check" "$folder/missing" 2>"$folder/output"
[ $? -eq 2 ] || { echo "A missing folder must not pass"; failed=1; }

[ "$failed" -eq 0 ] && echo "The search finds every planted call"
exit "$failed"
