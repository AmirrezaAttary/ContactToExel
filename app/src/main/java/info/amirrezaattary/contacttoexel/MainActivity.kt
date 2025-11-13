package info.amirrezaattary.contacttoexel

import android.Manifest
import android.content.ContentResolver
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.FileProvider
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.io.FileOutputStream

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ContactToExcelApp()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactToExcelApp() {
    val context = LocalContext.current
    var statusText by remember { mutableStateOf("برای شروع دکمه زیر را بزنید") }
    var isProcessing by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            statusText = "در حال خواندن مخاطبین..."
            isProcessing = true
            val contacts = getAllContacts(context.contentResolver)
            if (contacts.isEmpty()) {
                statusText = "مخاطبی یافت نشد"
            } else {
                val file = exportContactsToExcel(context, contacts)
                statusText = "فایل ذخیره شد: ${file.name}"
                shareFile(context, file)
            }
            isProcessing = false
        } else {
            statusText = "دسترسی به مخاطبین داده نشد"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("تبدیل مخاطبین به Excel", fontWeight = FontWeight.Bold) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(text = statusText, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = {
                    permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                },
                enabled = !isProcessing
            ) {
                Text("گرفتن مخاطبین و ساخت Excel")
            }

            if (isProcessing) {
                Spacer(modifier = Modifier.height(20.dp))
                CircularProgressIndicator()
            }
        }
    }
}

fun getAllContacts(resolver: ContentResolver): List<Pair<String, String>> {
    val list = mutableListOf<Pair<String, String>>()
    val cursor = resolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        ),
        null, null, null
    )

    cursor?.use {
        val nameIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
        val numberIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
        while (it.moveToNext()) {
            val name = it.getString(nameIndex)?.trim() ?: ""
            var number = it.getString(numberIndex) ?: ""

            // حذف فاصله، خط تیره، پرانتز و غیره
            number = number.replace("[^+0-9]".toRegex(), "")

            // یکسان‌سازی فرمت شماره‌ها:
            number = when {
                number.startsWith("+98") -> number.replace("+98", "0")
                number.startsWith("0098") -> number.replaceFirst("0098", "0")
                else -> number
            }

            // فقط شماره‌هایی که حداقل 10 رقم دارند
            if (number.length >= 10) {
                list.add(Pair(name, number))
            }
        }
    }

    // حذف شماره‌های تکراری
    return list.distinctBy { it.second }
}

fun exportContactsToExcel(context: android.content.Context, contacts: List<Pair<String, String>>): File {
    val workbook = XSSFWorkbook()
    val sheet = workbook.createSheet("Contacts")

    val header = sheet.createRow(0)
    header.createCell(0).setCellValue("نام")
    header.createCell(1).setCellValue("شماره تلفن")

    for ((i, contact) in contacts.withIndex()) {
        val row = sheet.createRow(i + 1)
        row.createCell(0).setCellValue(contact.first)
        row.createCell(1).setCellValue(contact.second)
    }

    val file = File(context.getExternalFilesDir(null), "contacts.xlsx")
    FileOutputStream(file).use { workbook.write(it) }
    workbook.close()

    return file
}

fun shareFile(context: android.content.Context, file: File) {
    val uri: Uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.provider",
        file
    )

    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    context.startActivity(Intent.createChooser(shareIntent, "اشتراک‌گذاری فایل با..."))
}
