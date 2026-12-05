package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.engineerdilnawaz.landrop.core.Node
import io.github.engineerdilnawaz.landrop.core.PairView

@Composable fun NotificationsScreen(node: Node, incoming: List<PairView>, go: Go, modifier: Modifier) = Column(modifier) { Header("Notifications") }
