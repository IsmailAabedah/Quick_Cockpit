package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.strings.AppDrawerLabels
import com.example.ui.strings.CockpitStrings

@Composable
internal fun AppDrawerToolsRow(
    strings: CockpitStrings,
    labels: AppDrawerLabels,
    onLaunchPhoneLink: () -> Unit,
    onOpenFileManager: () -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenFactoryCarSettings: () -> Unit,
    onOpenAndroidSettings: () -> Unit,
    onPickApkToInstall: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AssistChip(
            onClick = onLaunchPhoneLink,
            label = { Text(strings.phoneLinkLaunch, maxLines = 1) },
            leadingIcon = { Icon(Icons.Filled.Apps, null, Modifier.size(15.dp)) }
        )
        AssistChip(
            onClick = onOpenFileManager,
            label = { Text(strings.fileManagerLabel, maxLines = 1) },
            leadingIcon = { Icon(Icons.Filled.FolderOpen, null, Modifier.size(15.dp)) }
        )
        AssistChip(
            onClick = onOpenBrowser,
            label = { Text(strings.browserLabel, maxLines = 1) },
            leadingIcon = { Icon(Icons.Filled.Language, null, Modifier.size(15.dp)) }
        )
        Box {
            AssistChip(
                onClick = { expanded = true },
                label = { Text(labels.moreToolsLabel, maxLines = 1) },
                leadingIcon = { Icon(Icons.Filled.Build, null, Modifier.size(15.dp)) },
                modifier = Modifier.testTag("app_more_tools_button")
            )
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(
                    text = { Text(strings.carSettingsLabel, maxLines = 1) },
                    leadingIcon = { Icon(Icons.Filled.Build, null) },
                    onClick = {
                        expanded = false
                        onOpenFactoryCarSettings()
                    },
                    modifier = Modifier.testTag("app_more_tools_car_settings")
                )
                DropdownMenuItem(
                    text = { Text(strings.androidSettingsLabel, maxLines = 1) },
                    leadingIcon = { Icon(Icons.Filled.Settings, null) },
                    onClick = {
                        expanded = false
                        onOpenAndroidSettings()
                    },
                    modifier = Modifier.testTag("app_more_tools_android_settings")
                )
                DropdownMenuItem(
                    text = { Text(strings.installApkUsb, maxLines = 1) },
                    leadingIcon = { Icon(Icons.Filled.Apps, null) },
                    onClick = {
                        expanded = false
                        onPickApkToInstall()
                    },
                    modifier = Modifier.testTag("app_more_tools_install_apk")
                )
            }
        }
    }
}
