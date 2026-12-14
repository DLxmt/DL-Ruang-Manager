package com.example

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.DlRuangApp
import com.example.ui.viewmodel.WorkspaceViewModel
import java.io.File

class MainActivity : ComponentActivity() {
    private val workspaceViewModel: WorkspaceViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sanitizeWebViewVariationsSeeds()
        enableEdgeToEdge()
        setContent {
            DlRuangApp(viewModel = workspaceViewModel)
        }
    }

    private fun sanitizeWebViewVariationsSeeds() {
        runCatching {
            val webViewDir = getDir("webview", Context.MODE_PRIVATE)
            cleanSeedFilesRecursively(webViewDir, maxDepth = 2)
        }
    }

    private fun cleanSeedFilesRecursively(dir: File, maxDepth: Int) {
        if (!dir.exists() || !dir.isDirectory || maxDepth < 0) return
        dir.listFiles()?.forEach { file ->
            if (file.isDirectory) {
                cleanSeedFilesRecursively(file, maxDepth - 1)
            } else if (file.name.startsWith("variations_seed") || file.name.startsWith("variations_stamp")) {
                file.delete()
            }
        }
    }
}
