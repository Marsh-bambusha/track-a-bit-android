package dev.track

import androidx.compose.runtime.*
import androidx.compose.material3.*
import kotlinx.coroutines.launch
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import dev.track.data.Entry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private fun quote(value:String):String {
    val safe=if(value.trimStart().firstOrNull() in listOf('=','+','-','@')) "'$value" else value
    return "\"" + safe.replace("\"","\"\"") + "\""
}
fun csv(rows:List<Entry>)=buildString {
    appendLine("day,kind,name,meal,amount,unit,kcal,protein_g,carbs_g,fat_g,burned_kcal")
    rows.filterNot { it.kind=="Recipe" }.forEach { row ->
        val unit=when(row.kind) { "Food"->"g"; "Weight"->"kg"; "Workout"->"min"; "Water"->"ml"; else->"count" }
        with(row.nutrients) {
            appendLine(listOf(row.day,row.kind,quote(row.name),quote(row.meal),row.amount,unit,kcal,protein,carbs,fat,row.energy).joinToString(","))
        }
    }
}
suspend fun exportDiary(context:Context,rows:List<Entry>)=withContext(Dispatchers.IO) {
    val name="diary-${System.currentTimeMillis()}.csv"
    if(Build.VERSION.SDK_INT>=29) {
        val resolver=context.contentResolver
        val values=ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME,name)
            put(MediaStore.MediaColumns.MIME_TYPE,"text/csv")
            put(MediaStore.MediaColumns.IS_PENDING,1)
        }
        val uri=checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values))
        try {
            checkNotNull(resolver.openOutputStream(uri)).bufferedWriter().use { it.write(csv(rows)) }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING,0)
            check(resolver.update(uri,values,null,null)==1)
            "Downloads/$name"
        } catch(e:Exception) {
            resolver.delete(uri,null,null)
            throw e
        }
    } else {
        val file=File(checkNotNull(context.getExternalFilesDir(null)),name)
        file.writeText(csv(rows))
        file.absolutePath
    }
}

@Composable fun ExportButton(rows:List<Entry>) {
    val scope=rememberCoroutineScope()
    val context=androidx.compose.ui.platform.LocalContext.current
    var status by remember { mutableStateOf("") }
    Text("Export includes private diary data. Keep the local CSV file secure.")
    OutlinedButton({
        status="Saving…"
        scope.launch {
            status=try { exportDiary(context,rows) }
            catch(e:kotlinx.coroutines.CancellationException) { throw e }
            catch(e:Exception) { "Could not export. Check available storage." }
        }
    },enabled=status!="Saving…") { Text("Export CSV to device") }
    if(status.isNotEmpty()) Text(status)
}
