package com.swp81x.nrsuite.ui

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class PhoneFile(val id:String,val name:String,val mime:String,val bytes:Long) {
    val folder get()=mime==DocumentsContract.Document.MIME_TYPE_DIR
}

/** Phone-only document browser. Scope is the folder the user grants through Android's picker. */
@Composable fun NativeFilesScreen(viewModel:com.swp81x.nrsuite.MainViewModel) {
    val native=viewModel.phoneSession
    var media by remember { mutableStateOf(org.json.JSONObject()) }
    val mediaScope=rememberCoroutineScope()
    LaunchedEffect(native) {
        while(kotlinx.coroutines.currentCoroutineContext().isActive) {
            runCatching { native?.sendCommand("PHONE_MSC_STATUS",timeoutMs=3000) }.getOrNull()?.let { media=it }
            kotlinx.coroutines.delay(1000)
        }
    }
    DisposableEffect(native) { onDispose { viewModel.stopPhoneMedia() } }
    val imagePicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) mediaScope.launch {
            runCatching { native?.sendCommand("PHONE_MSC_ATTACH",org.json.JSONObject().put("uri",uri.toString()),timeoutMs=15000) }
                .fold(onSuccess={ if(it!=null) media=it },onFailure={ media=org.json.JSONObject().put("msg",it.message) })
        }
    }
    val context=LocalContext.current
    val prefs=remember { context.getSharedPreferences("native-phone-files",0) }
    var tree by remember { mutableStateOf(prefs.getString("tree",null)?.let(Uri::parse)) }
    var stack by remember { mutableStateOf(listOf<String>()) }
    var rows by remember { mutableStateOf(listOf<PhoneFile>()) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var truncated by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PhoneFile?>(null) }
    val scope=rememberCoroutineScope()
    val chooser=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { selected ->
        if(selected!=null) runCatching {
            context.contentResolver.takePersistableUriPermission(selected,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            prefs.edit().putString("tree",selected.toString()).apply();tree=selected;stack=emptyList();error=null
        }.onFailure { error=it.message ?: "Folder permission could not be retained" }
    }
    LaunchedEffect(tree,stack,refresh) {
        val root=tree ?: return@LaunchedEffect
        loading=true
        try {
            val parent=stack.lastOrNull() ?: DocumentsContract.getTreeDocumentId(root)
            val result=withContext(Dispatchers.IO) {
                val output=mutableListOf<PhoneFile>()
                val query=DocumentsContract.buildChildDocumentsUriUsingTree(root,parent)
                context.contentResolver.query(query,arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE),null,null,null)?.use { cursor ->
                    while(output.size<201 && cursor.moveToNext()) output+=PhoneFile(cursor.getString(0),cursor.getString(1),cursor.getString(2),cursor.getLong(3))
                } ?: error("The document provider did not return this folder")
                output
            }
            truncated=result.size>200;rows=result.take(200).sortedWith(compareBy<PhoneFile> { !it.folder }.thenBy { it.name });error=null
        } catch(e:CancellationException) { throw e }
        catch(e:Exception) { error=e.message;rows=emptyList() }
        finally { if(currentCoroutineContext().isActive) loading=false }
    }
    Column(Modifier.fillMaxSize().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text("Phone files",style=MaterialTheme.typography.titleLarge)
        Text("Choose a folder to browse, open and delete its files. Android controls access to that folder. USB drive emulation is a separate gadget function.",style=MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Button(onClick={ chooser.launch(tree) }) { Text("Choose folder") }
            OutlinedButton(onClick={ refresh++ },enabled=tree!=null && !loading) { Text("Refresh") }
            if(stack.isNotEmpty()) TextButton(onClick={ stack=stack.dropLast(1) }) { Text("Up") }
        }
        Text("USB read-only disk image",style=MaterialTheme.typography.titleMedium)
        Text(media.optString("msg","Checking the configured USB mass-storage function..."),style=MaterialTheme.typography.bodySmall)
        if(media.optBoolean("available")) {
            Text("Choose a sector-aligned raw image up to 256 MiB. NRSuite exports a private read-only copy and ejects it when this screen/app closes.",style=MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled=!media.optBoolean("active") && !media.optBoolean("preparing"),onClick={ imagePicker.launch(arrayOf("application/octet-stream","application/x-iso9660-image","*/*")) }) { Text("Choose image") }
                TextButton(onClick=viewModel::stopPhoneMedia) { Text("Eject image") }
            }
        }
        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it,color=MaterialTheme.colorScheme.error) }
        if(truncated) Text("Showing the first 200 entries. Use a smaller folder for the full listing.")
        LazyColumn(Modifier.weight(1f)) {
            items(rows,key={ it.id }) { row ->
                Row(Modifier.fillMaxWidth().padding(vertical=6.dp)) {
                    Column(Modifier.weight(1f).clickable {
                        if(row.folder) stack=stack+row.id
                        else tree?.let { root -> runCatching {
                            val uri=DocumentsContract.buildDocumentUriUsingTree(root,row.id)
                            context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,row.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                        }.onFailure { error=it.message } }
                    }) {
                        Text(row.name,maxLines=2)
                        Text(if(row.folder) "Folder" else "${row.bytes} bytes",style=MaterialTheme.typography.bodySmall)
                    }
                    if(!row.folder) TextButton(onClick={ pendingDelete=row }) { Text("Delete") }
                }
                HorizontalDivider()
            }
        }
    }
    pendingDelete?.let { row -> AlertDialog(onDismissRequest={ pendingDelete=null },title={ Text("Delete file?") },
        text={ Text(row.name) },dismissButton={ TextButton(onClick={ pendingDelete=null }) { Text("Cancel") } },
        confirmButton={ TextButton(onClick={
            pendingDelete=null
            val root=tree ?: return@TextButton
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { check(DocumentsContract.deleteDocument(context.contentResolver,DocumentsContract.buildDocumentUriUsingTree(root,row.id))) } }
                    .onFailure { error=it.message }
                refresh++
            }
        }) { Text("Delete") } }) }
}
