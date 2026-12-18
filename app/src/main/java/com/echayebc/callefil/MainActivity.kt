package com.echayebc.callefil

import android.Manifest
import android.app.role.RoleManager
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    private var onPickedPhone: ((String) -> Unit)? = null
    private var onPermissionsUpdated: (() -> Unit)? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onPermissionsUpdated?.invoke()
    }

    private val roleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { }

    private val pickContactLauncher = registerForActivityResult(
        ActivityResultContracts.PickContact()
    ) { contactUri: Uri? ->
        if (contactUri == null) return@registerForActivityResult
        val phone = extractPhoneFromContactUri(contactUri)
        if (!phone.isNullOrBlank()) {
            onPickedPhone?.invoke(phone)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val perms = buildList {
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.READ_CALL_LOG)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()

        permissionLauncher.launch(perms)

        setContent {
            MaterialTheme {
                CallFilterScreen(
                    onRequestScreeningRole = { requestScreeningRole() },
                    onPickContact = { callback ->
                        onPickedPhone = callback
                        pickContactLauncher.launch(null)
                    },
                    onBindPermissionRefresh = { refresh ->
                        onPermissionsUpdated = refresh
                    }
                )
            }
        }
    }

    private fun extractPhoneFromContactUri(contactUri: Uri): String? {
        val id = contactUri.lastPathSegment ?: return null
        return try {
            contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                arrayOf(id),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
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
private fun CallFilterScreen(
    onRequestScreeningRole: () -> Unit,
    onPickContact: ((String) -> Unit) -> Unit,
    onBindPermissionRefresh: ((() -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    var blockAll by remember { mutableStateOf(WhitelistStore.isBlockAllEnabled(context)) }
    var allowContacts by remember { mutableStateOf(WhitelistStore.isAllowContactsEnabled(context)) }
    var input by remember { mutableStateOf("") }
    var whitelist by remember { mutableStateOf(WhitelistStore.getWhitelist(context).toList().sorted()) }
    var selectedTab by remember { mutableStateOf(0) }
    var callLogs by remember { mutableStateOf<List<CallLogEntry>>(emptyList()) }

    fun reloadLogs() {
        val hasLogPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
        callLogs = if (hasLogPerm) CallLogReader.readAllCalls(context) else emptyList()
    }

    LaunchedEffect(Unit) {
        onBindPermissionRefresh?.invoke { reloadLogs() }
        reloadLogs()
    }

    Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                IconButton(onClick = {
                    onPickContact { pickedPhone ->
                        whitelist = WhitelistStore.addNumber(context, pickedPhone).toList().sorted()
                    }
                }) {
                    Icon(Icons.Default.Contacts, contentDescription = "اختيار من جهات الاتصال")
                }
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }) {
                    Text("القائمة البيضاء (${whitelist.size})", modifier = Modifier.padding(10.dp))
                }
                Tab(selected = selectedTab == 1, onClick = {
                    selectedTab = 1
                    reloadLogs()
                }) {
                    Text("سجل المكالمات (${callLogs.size})", modifier = Modifier.padding(10.dp))
                }
            }

            if (selectedTab == 0) {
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
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { reloadLogs() }) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("تحديث السجل")
                    }
                }

                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(callLogs, key = { "${it.number}_${it.formattedTime}_${it.typeLabel}" }) { entry ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.name, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        "${entry.number} • ${entry.typeLabel} • ${entry.formattedTime}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                IconButton(onClick = {
                                    whitelist = WhitelistStore.addNumber(context, entry.number).toList().sorted()
                                }) {
                                    Icon(Icons.Default.Add, contentDescription = "إضافة للقائمة البيضاء")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
