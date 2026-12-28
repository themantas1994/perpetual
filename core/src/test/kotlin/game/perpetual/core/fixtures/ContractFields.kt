package game.perpetual.core.fixtures

import game.perpetual.core.contracts.SimState
import java.lang.reflect.Field
import java.lang.reflect.Modifier

/** The fields behind the properties of a contract type: first the public ones, then those that only the type itself uses. */
internal fun contractFields(type: Class<*>): Pair<List<Field>, List<Field>> {
    val methods = type.methods.filter { it.parameterCount == 0 }.map { it.name }.toSet()
    return type.declaredFields
        .filter { !Modifier.isStatic(it.modifiers) }
        .onEach { it.isAccessible = true }
        .partition { it.name in methods || "get" + it.name.replaceFirstChar(Char::uppercaseChar) in methods }
}

internal fun isContract(value: Any): Boolean = value !is Enum<*> && value.javaClass.name.startsWith(SimState::class.java.packageName)

internal fun sizeOf(array: Any): Int = java.lang.reflect.Array.getLength(array)

internal fun elementOf(array: Any, i: Int): Any? = java.lang.reflect.Array.get(array, i)
