package com.echayebc.callefil

import android.Manifest
import android.app.role.RoleManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    private val roleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val perms = buildList {
            add(Manifest.permission.READ_CONTACTS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        permissionLauncher.launch(perms)

        setContent {
            MaterialTheme {
                CallFilterScreen(onRequestScreeningRole = { requestScreeningRole() })
            }
        }
    }

    private fun requestScreeningRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
            ) {
                roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
            }
        }
    }
}

@Composable
private fun CallFilterScreen(onRequestScreeningRole: () -> Unit) {
    val context = LocalContext.current
    var blockAll by remember { mutableStateOf(WhitelistStore.isBlockAllEnabled(context)) }
    var allowContacts by remember { mutableStateOf(WhitelistStore.isAllowContactsEnabled(context)) }
    var input by remember { mutableStateOf("") }
    var whitelist by remember { mutableStateOf(WhitelistStore.getWhitelist(context).toList().sorted()) }

    Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("callefil - حظر المكالمات", style = MaterialTheme.typography.headlineSmall)

            Button(onClick = onRequestScreeningRole, modifier = Modifier.fillMaxWidth()) {
                Text("تفعيل خدمة فحص المكالمات مع الهاتف")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("حظر جميع المكالمات (عدا القائمة البيضاء)")
                Switch(
                    checked = blockAll,
                    onCheckedChange = {
                        blockAll = it
                        WhitelistStore.setBlockAllEnabled(context, it)
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("السماح لجهات الاتصال المحفوظة")
                Switch(
                    checked = allowContacts,
                    onCheckedChange = {
                        allowContacts = it
                        WhitelistStore.setAllowContactsEnabled(context, it)
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("إضافة رقم للقائمة البيضاء") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                Button(onClick = {
                    if (input.isNotBlank()) {
                        whitelist = WhitelistStore.addNumber(context, input).toList().sorted()
                        input = ""
                    }
                }) {
                    Text("إضافة")
                }
            }

            Text("القائمة البيضاء (${whitelist.size})", style = MaterialTheme.typography.titleMedium)

            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(whitelist, key = { it }) { number ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(number)
                            IconButton(onClick = {
                                whitelist = WhitelistStore.removeNumber(context, number).toList().sorted()
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف")
                            }
                        }
                    }
                }
            }
        }
    }
}
