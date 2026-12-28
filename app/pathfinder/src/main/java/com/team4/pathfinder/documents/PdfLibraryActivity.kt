package com.team4.pathfinder.documents

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PdfLibraryActivity : ComponentActivity() {
    private lateinit var store: PdfDocumentStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = PdfDocumentStore(this)
        setContent {
            MaterialTheme {
                var documents by remember { mutableStateOf(store.list()) }
                var selected by remember { mutableStateOf<ImportedPdf?>(null) }
                var busy by remember { mutableStateOf(false) }
                var message by remember { mutableStateOf("Your PDFs stay on this device.") }
                val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) {
                        busy = true
                        message = "Copying and extracting PDF text…"
                        lifecycleScope.launch {
                            try {
                                val imported = withContext(Dispatchers.IO) { store.import(uri) }
                                documents = withContext(Dispatchers.IO) { store.list() }
                                selected = imported
                                message = "Imported ${imported.info.pages} pages successfully."
                            } catch (e: Exception) {
                                message = e.message ?: "Could not import this PDF."
                            } finally { busy = false }
                        }
                    }
                }
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("My learning PDFs", style = MaterialTheme.typography.headlineSmall)
                            OutlinedButton(onClick = { finish() }) { Text("Close") }
                        }
                        Text("Import lecture notes, textbooks and question banks. Text extraction works offline.")
                        Button(onClick = { picker.launch(arrayOf("application/pdf")) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Import a PDF") }
                        if (busy) CircularProgressIndicator()
                        Text(message, style = MaterialTheme.typography.bodySmall)
                        Text("Imported documents", style = MaterialTheme.typography.titleMedium)
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(documents, key = { it.id }) { doc ->
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(doc.name, style = MaterialTheme.typography.titleMedium)
                                        Text("${doc.pages} pages · ${doc.textChars} extracted characters", style = MaterialTheme.typography.bodySmall)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(onClick = {
                                                busy = true
                                                lifecycleScope.launch {
                                                    selected = withContext(Dispatchers.IO) { store.load(doc.id) }
                                                    busy = false
                                                }
                                            }, enabled = !busy) { Text("Preview text") }
                                            OutlinedButton(onClick = {
                                                lifecycleScope.launch {
                                                    withContext(Dispatchers.IO) { store.delete(doc.id) }
                                                    documents = withContext(Dispatchers.IO) { store.list() }
                                                    if (selected?.info?.id == doc.id) selected = null
                                                    message = "Document deleted from this device."
                                                }
                                            }) { Text("Delete") }
                                        }
                                    }
                                }
                            }
                        }
                        selected?.let { pdf ->
                            Text("Preview: ${pdf.info.name}", style = MaterialTheme.typography.titleMedium)
                            val preview = pdf.pages.take(2).joinToString("\n\n") { "Page ${it.number}\n${it.text.take(900)}" }
                            Text(preview.ifBlank { "No preview text available." }, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}