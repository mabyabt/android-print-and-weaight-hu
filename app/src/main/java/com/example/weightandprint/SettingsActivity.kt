package com.example.weightandprint

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.net.InetSocketAddress
import java.net.Socket

class SettingsActivity : AppCompatActivity() {

    private lateinit var etPrinterIp: EditText
    private lateinit var etProdList: EditText
    private lateinit var etSulySize: EditText
    private lateinit var etSulyY: EditText
    private lateinit var cbAllerEnabled: CheckBox
    private lateinit var ivLabelPreview: ImageView
    private lateinit var lvFoundPrinters: ListView

    private var logoUri: Uri? = null
    private val foundPrintersList = mutableListOf<String>()
    private lateinit var listAdapter: ArrayAdapter<String>

    // Képválasztó a logóhoz
    private val getContent = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            logoUri = it
            updatePreview()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        // UI elemek bekötése
        etPrinterIp = findViewById(R.id.etPrinterIp)
        etProdList = findViewById(R.id.etProdList)
        etSulySize = findViewById(R.id.etSulySize)
        etSulyY = findViewById(R.id.etSulyY)
        cbAllerEnabled = findViewById(R.id.cbAllerEnabled)
        ivLabelPreview = findViewById(R.id.ivLabelPreview)
        lvFoundPrinters = findViewById(R.id.lvFoundPrinters)

        listAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, foundPrintersList)
        lvFoundPrinters.adapter = listAdapter

        // Eseménykezelők az élő előnézethez
        val previewWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { updatePreview() }
        }
        etSulySize.addTextChangedListener(previewWatcher)
        etSulyY.addTextChangedListener(previewWatcher)
        cbAllerEnabled.setOnCheckedChangeListener { _, _ -> updatePreview() }

        loadSettings()

        // Gombok
        findViewById<Button>(R.id.btnSelectLogo).setOnClickListener {
            getContent.launch("image/*")
        }

        findViewById<Button>(R.id.btnDiscover).setOnClickListener {
            discoverPrinters()
        }

        findViewById<Button>(R.id.btnSave).setOnClickListener {
            saveSettings()
        }

        lvFoundPrinters.setOnItemClickListener { _, _, position, _ ->
            val info = foundPrintersList[position]
            val ip = info.substringAfter("(").substringBefore(")")
            etPrinterIp.setText(ip)
        }
    }

    private fun updatePreview() {
        // Címke szimuláció (400x200 px)
        val bitmap = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val paint = Paint().apply {
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }

        // 1. Logó rajzolása (ha van)
        logoUri?.let {
            try {
                val inputStream = contentResolver.openInputStream(it)
                val rawLogo = BitmapFactory.decodeStream(inputStream)
                val scaledLogo = Bitmap.createScaledBitmap(rawLogo, 60, 60, true)
                canvas.drawBitmap(scaledLogo, 170f, 10f, null)
            } catch (e: Exception) { e.printStackTrace() }
        }

        // 2. Szövegek rajzolása a beállított Y koordináta alapján
        val fontSize = etSulySize.text.toString().toFloatOrNull() ?: 40f
        val posY = etSulyY.text.toString().toFloatOrNull() ?: 120f

        paint.textSize = fontSize
        canvas.drawText("PÉLDA TERMÉK", 200f, posY, paint)

        paint.textSize = fontSize * 0.7f
        canvas.drawText("Súly: 0.520 kg", 200f, posY + fontSize, paint)

        if (cbAllerEnabled.isChecked) {
            paint.textSize = 24f
            paint.typeface = Typeface.DEFAULT
            canvas.drawText("Allergének: Tej, Glutén", 200f, 185f, paint)
        }

        ivLabelPreview.setImageBitmap(bitmap)
    }

    private fun discoverPrinters() {
        foundPrintersList.clear()
        listAdapter.notifyDataSetChanged()
        val nsdManager = getSystemService(Context.NSD_SERVICE) as NsdManager
        val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(service: NsdServiceInfo) {
                nsdManager.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onServiceResolved(resolvedService: NsdServiceInfo) {
                        runOnUiThread {
                            val ip = resolvedService.host.hostAddress
                            if (!foundPrintersList.any { it.contains(ip) }) {
                                foundPrintersList.add("${resolvedService.serviceName} ($ip)")
                                listAdapter.notifyDataSetChanged()
                            }
                        }
                    }
                    override fun onResolveFailed(si: NsdServiceInfo, err: Int) {}
                })
            }
            override fun onDiscoveryStarted(s: String) {}
            override fun onServiceLost(s: NsdServiceInfo) {}
            override fun onDiscoveryStopped(s: String) {}
            override fun onStartDiscoveryFailed(s: String, i: Int) {}
            override fun onStopDiscoveryFailed(s: String, i: Int) {}
        }
        nsdManager.discoverServices("_pdl-datastream._tcp", NsdManager.PROTOCOL_DNS_SD, discoveryListener)
    }

    private fun loadSettings() {
        val prefs = getSharedPreferences("PrinterPrefs", MODE_PRIVATE)
        etPrinterIp.setText(prefs.getString("printer_ip", ""))
        etProdList.setText(prefs.getString("prod_list", "Kenyér, Kifli"))
        etSulySize.setText(prefs.getInt("suly_size", 40).toString())
        etSulyY.setText(prefs.getInt("suly_y", 120).toString())
        cbAllerEnabled.isChecked = prefs.getBoolean("aller_enabled", true)
        val uriStr = prefs.getString("logo_uri", null)
        if (uriStr != null) logoUri = Uri.parse(uriStr)
        updatePreview()
    }

    private fun saveSettings() {
        val ip = etPrinterIp.text.toString().trim()
        getSharedPreferences("PrinterPrefs", MODE_PRIVATE).edit().apply {
            putString("printer_ip", ip)
            putString("prod_list", etProdList.text.toString())
            putInt("suly_size", etSulySize.text.toString().toIntOrNull() ?: 40)
            putInt("suly_y", etSulyY.text.toString().toIntOrNull() ?: 120)
            putBoolean("aller_enabled", cbAllerEnabled.isChecked)
            putString("logo_uri", logoUri?.toString())
            apply()
        }

        Thread {
            try {
                val socket = Socket()
                socket.connect(InetSocketAddress(ip, 9100), 1500)
                socket.close()
                runOnUiThread {
                    Toast.makeText(this, "Mentve és elérhető!", Toast.LENGTH_SHORT).show()
                    finish()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Mentve, de a nyomtató nem válaszol!", Toast.LENGTH_LONG).show()
                    finish()
                }
            }
        }.start()
    }
}