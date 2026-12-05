package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import io.github.engineerdilnawaz.landrop.core.Node
import io.github.engineerdilnawaz.landrop.core.PairView

@Composable fun NotificationsScreen(node: Node, incoming: List<PairView>, go: Go) = Column { Header("Notifications", "Pairing, chat history, new devices and your clipboard", back = { go.back() }) }
