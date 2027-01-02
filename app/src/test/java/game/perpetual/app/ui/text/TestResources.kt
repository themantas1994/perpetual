package game.perpetual.app.ui.text

import android.content.res.Resources
import game.perpetual.app.R
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The app's strings, read from the resource files, so that sentences can be built on the computer. It does as much of the Android
 * rules as these strings use: `\'`, `\"`, `\n` and positional arguments.
 */
@Suppress("DEPRECATION")
class TestResources : Resources(null, null, null) {
    private val strings = HashMap<String, String>()
    private val names = R.string::class.java.fields.associate { it.getInt(null) to it.name }
    private val ids = names.entries.associate { it.value to it.key }

    init {
        for (file in listOf("strings.xml", "tree.xml")) {
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/values/$file"))
            val list = doc.getElementsByTagName("string")
            for (i in 0 until list.length) {
                val node = list.item(i)
                val name = node.attributes.getNamedItem("name").nodeValue
                strings[name] = node.textContent.replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n").replace("\\?", "?")
            }
        }
    }

    override fun getString(id: Int): String = strings.getValue(names.getValue(id))

    override fun getString(id: Int, vararg formatArgs: Any?): String = String.format(getString(id), *formatArgs)

    override fun getIdentifier(name: String, defType: String?, defPackage: String?): Int = ids[name] ?: 0

    override fun getResourcePackageName(resid: Int): String = "game.perpetual.app"
}
