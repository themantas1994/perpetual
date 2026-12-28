package game.perpetual.tools

import game.perpetual.tools.balance.balance
import game.perpetual.tools.soak.soak
import game.perpetual.tools.speed.speed
import game.perpetual.tools.treecheck.treeCheck
import kotlin.system.exitProcess

/** Each command gets the words after its name and returns the exit code. */
private val commands: Map<String, (List<String>) -> Int> = mapOf(
    "speed" to ::speed,
    "soak" to ::soak,
    "balance" to ::balance,
    "treecheck" to ::treeCheck,
)

fun main(args: Array<String>): Unit = exitProcess(run(args.toList()))

internal fun run(args: List<String>): Int {
    val command = commands[args.firstOrNull()]
    if (command == null) {
        System.err.println(
            "Usage: ./gradlew :tools:run --args=\"<command> ...\", where <command> is one of: ${commands.keys.joinToString()}",
        )
        return 2
    }
    return command(args.drop(1))
}

internal fun notBuiltYet(command: String, assignment: String): Int {
    System.err.println("$command is not built yet ($assignment)")
    return 2
}
