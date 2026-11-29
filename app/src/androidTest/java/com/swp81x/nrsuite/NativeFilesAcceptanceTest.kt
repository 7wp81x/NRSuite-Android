package com.swp81x.nrsuite

import android.net.Uri
import android.provider.DocumentsContract
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.swp81x.nrsuite.ui.NativeFilesScreen
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Real Android document picker. Creates and deletes only a nonce-named fixture folder. */
@RunWith(AndroidJUnit4::class)
class NativeFilesAcceptanceTest {
    @get:Rule val compose=createAndroidComposeRule<MainActivity>()
    private val instrumentation get()=InstrumentationRegistry.getInstrumentation()
    private val context get()=instrumentation.targetContext
    private fun shell(command:String) {
        val p=ProcessBuilder("su","-c",command).redirectErrorStream(true).start()
        val output=p.inputStream.bufferedReader().readText()
        check(p.waitFor(10,TimeUnit.SECONDS) && p.exitValue()==0) { "Fixture filesystem operation failed: ${output.take(120)}" }
    }
    private fun systemNode(text:String,timeout:Long=7000):AccessibilityNodeInfo? {
        val end=System.currentTimeMillis()+timeout
        while(System.currentTimeMillis()<end) {
            val queue=java.util.ArrayDeque<AccessibilityNodeInfo>()
            instrumentation.uiAutomation.rootInActiveWindow?.let(queue::add)
            while(queue.isNotEmpty()) {
                val node=queue.removeFirst()
                if(node.text?.toString()?.equals(text,ignoreCase=true)==true) return node
                for(i in 0 until node.childCount) node.getChild(i)?.let(queue::add)
            }
            Thread.sleep(100)
        }
        return null
    }
    private fun clickSystem(text:String,optional:Boolean=false) {
        var node=systemNode(text,if(optional) 1500 else 7000)
        if(optional && node==null) return
        check(node!=null) { "Document picker did not show $text" }
        repeat(6) {
            if(node?.isClickable==true) { check(node!!.performAction(AccessibilityNodeInfo.ACTION_CLICK));return }
            node=node?.parent
        }
        error("Document picker action not clickable: $text")
    }
    private fun filesScreen() {
        compose.runOnUiThread {
            compose.activity.setContent { MaterialTheme { NativeFilesScreen((context.applicationContext as NrSuiteApplication).controller) } }
        }
    }
    @Test fun scopedFolderBrowseDeleteAndPermissionPersistence() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("nativeHardwareAcceptance")=="true")
        val name="NRSuite-acceptance-"+UUID.randomUUID().toString()
        val base="/sdcard/Documents/$name"
        check(Regex("/sdcard/Documents/NRSuite-acceptance-[0-9a-f-]{36}").matches(base))
        val tree=DocumentsContract.buildTreeDocumentUri("com.android.externalstorage.documents","primary:Documents/$name")
        val prefs=context.getSharedPreferences("native-phone-files",0)
        val previous=prefs.getString("tree",null)
        val report=JSONObject().put("passed",false)
        try {
            shell("mkdir -p '$base/sub'; printf fixture > '$base/fixture.txt'; printf nested > '$base/sub/nested.txt'")
            prefs.edit().putString("tree",tree.toString()).commit()
            filesScreen()
            compose.onNodeWithText("Choose folder").performClick()
            check(systemNode("fixture.txt")!=null) { "Picker did not open the isolated fixture folder; no grant was approved" }
            clickSystem("Use this folder");clickSystem("Allow",optional=true)
            compose.waitUntil(12000) { runCatching { compose.onAllNodesWithText("fixture.txt").fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false) }
            assertTrue(context.contentResolver.persistedUriPermissions.any { it.uri==tree && it.isReadPermission && it.isWritePermission })
            report.put("real_folder_grant",true)
            compose.onNodeWithText("sub").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("nested.txt").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Up").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("fixture.txt").fetchSemanticsNodes().isNotEmpty() }
            report.put("folder_navigation",true)
            compose.onAllNodesWithText("Delete").onFirst().performClick()
            compose.onNodeWithText("Delete file?").assertIsDisplayed()
            compose.onNodeWithText("Cancel").performClick()
            compose.onNodeWithText("fixture.txt").assertIsDisplayed()
            report.put("cancel_preserves_file",true)
            compose.onAllNodesWithText("Delete").onFirst().performClick()
            compose.onAllNodesWithText("Delete").onLast().performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("fixture.txt").fetchSemanticsNodes().isEmpty() }
            assertFalse(File(base,"fixture.txt").exists())
            report.put("confirmed_owned_file_delete",true)
            compose.activityRule.scenario.recreate();filesScreen()
            compose.waitUntil(7000) { compose.onAllNodesWithText("sub").fetchSemanticsNodes().isNotEmpty() }
            report.put("folder_grant_survives_activity_recreation",true).put("passed",true)
        } finally {
            context.contentResolver.persistedUriPermissions.firstOrNull { it.uri==tree }?.let {
                context.contentResolver.releasePersistableUriPermission(tree,android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            prefs.edit().apply { if(previous==null) remove("tree") else putString("tree",previous) }.commit()
            shell("rm -f '$base/fixture.txt' '$base/sub/nested.txt'; rmdir '$base/sub' '$base'")
            File(context.filesDir,"expanded-file-browser.json").writeText(report.toString(2))
        }
    }
}
