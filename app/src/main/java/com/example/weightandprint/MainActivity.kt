package com.example.weightandprint

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.android.flexbox.FlexboxLayout
import java.net.InetSocketAddress
import java.net.Socket

class MainActivity : AppCompatActivity() {

    private lateinit var weightTextView: TextView
    private lateinit var productSpinner: Spinner
    private lateinit var allergenFlexBox: FlexboxLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        weightTextView = findViewById(R.id.weightTextView)
        productSpinner = findViewById(R.id.productSpinner)
        // Fontos: Itt már FlexboxLayout-ként kérjük le!
        allergenFlexBox = findViewById(R.id.allergenGrid)

        findViewById<ImageButton>(R.id.settingsButton).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        findViewById<Button>(R.id.btnPrintNow).setOnClickListener {
            printSilentESCP()
        }
    }

    override fun onResume() {
        super.onResume()
        setupDynamicUI()
    }

    private fun setupDynamicUI() {
        val prefs = getSharedPreferences("PrinterPrefs", MODE_PRIVATE)

        // --- 1. NAGY TERMÉKVÁLASZTÓ (Custom Adapter) ---
        val rawList = prefs.getString("prod_list", "Kenyér, Kifli, Zsemle") ?: ""
        val items = rawList.split(",").map { it.trim() }.filter { it.isNotEmpty() }

        val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent) as TextView
                v.textSize = 28f // Hatalmas betű a főképernyőn
                v.setTextColor(Color.parseColor("#FFD700")) // Sárga szín
                return v
            }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getDropDownView(position, convertView, parent) as TextView
                v.textSize = 30f // Hatalmas betű a választó listában
                v.setPadding(30, 40, 30, 40)
                return v
            }
        }
        productSpinner.adapter = adapter

        // --- 2. RESPONSIVE ALLERGÉN LISTA ---
        val allerEnabled = prefs.getBoolean("aller_enabled", true)
        allergenFlexBox.removeAllViews()

        if (allerEnabled) {
            val names = listOf(
                "Glutén", "Rákfélék", "Tojás", "Hal", "Mogyoró",
                "Szója", "Tej", "Diófélék", "Zeller", "Mustár",
                "Szezámmag", "Kén-dioxid", "Csillagfürt", "Puhatestűek"
            )

            names.forEach { name ->
                val cb = CheckBox(this).apply {
                    text = name
                    setTextColor(Color.WHITE)
                    textSize = 22f
                    setPadding(40, 20, 20, 20)
                    scaleX = 1.3f // Pipa megnövelése
                    scaleY = 1.3f
                }

                // Responsive Flexbox beállítások
                val params = FlexboxLayout.LayoutParams(
                    FlexboxLayout.LayoutParams.WRAP_CONTENT,
                    FlexboxLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(15, 12, 15, 12)
                    flexGrow = 1.0f // Kitölti a szabad helyet
                }

                cb.layoutParams = params
                allergenFlexBox.addView(cb)
            }
        }
    }

    private fun printSilentESCP() {
        val prefs = getSharedPreferences("PrinterPrefs", MODE_PRIVATE)
        val ip = prefs.getString("printer_ip", "") ?: ""

        if (ip.isEmpty()) {
            Toast.makeText(this, "Nincs IP cím!", Toast.LENGTH_LONG).show()
            return
        }

        Thread {
            try {
                val socket = Socket()
                socket.connect(InetSocketAddress(ip, 9100), 4000)
                val out = socket.getOutputStream()

                // ESC/P Inicializálás (Ablakmentes)
                out.write(byteArrayOf(0x1B, 0x40))
                out.write(byteArrayOf(0x1B, 0x69, 0x61, 0x00))
                out.write(byteArrayOf(0x1B, 0x74, 0x02))

                // Termék (Bold)
                out.write(byteArrayOf(0x1B, 0x45))
                val termek = "\n" + (productSpinner.selectedItem?.toString() ?: "N/A") + "\n"
                out.write(termek.toByteArray(charset("ISO-8859-2")))
                out.write(byteArrayOf(0x1B, 0x46))

                // Súly
                val suly = "Suly: ${weightTextView.text}\n"
                out.write(suly.toByteArray(charset("ISO-8859-2")))

                // Kiválasztott allergének
                val selected = mutableListOf<String>()
                for (i in 0 until allergenFlexBox.childCount) {
                    val child = allergenFlexBox.getChildAt(i)
                    if (child is CheckBox && child.isChecked) {
                        selected.add(child.text.toString())
                    }
                }

                if (selected.isNotEmpty()) {
                    val allerText = "Allergenek: " + selected.joinToString(", ") + "\n"
                    out.write(allerText.toByteArray(charset("ISO-8859-2")))
                }

                out.write(byteArrayOf(0x0C)) // Vágás parancs
                out.flush()
                socket.close()

                runOnUiThread {
                    Toast.makeText(this, "Nyomtatás kész!", Toast.LENGTH_SHORT).show()
                    for (i in 0 until allergenFlexBox.childCount) {
                        (allergenFlexBox.getChildAt(i) as CheckBox).isChecked = false
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Hiba: ${e.message}", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }
}