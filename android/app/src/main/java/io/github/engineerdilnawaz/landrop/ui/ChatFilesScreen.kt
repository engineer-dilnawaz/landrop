package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.engineerdilnawaz.landrop.core.Node
import io.github.engineerdilnawaz.landrop.core.PairView

@Composable fun ChatFilesScreen(node: Node, chatId: String, go: Go) = Column { Header("Media and files", back = { go.back() }) }
