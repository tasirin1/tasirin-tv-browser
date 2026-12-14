package com.tasirin.tvbrowser.settings

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import android.app.AlertDialog
import android.widget.Toast
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.tasirin.tvbrowser.data.PenyimpanSandi
import com.tasirin.tvbrowser.R

/** Pengaturan: mesin pencari, pointer, riwayat, HTTPS, cookie. */
class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, FragmentPengaturan())
            .commit()
    }

    class FragmentPengaturan : PreferenceFragmentCompat() {
        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.root_preferences, rootKey)
            findPreference<Preference>("hapus_sandi")
                ?.setOnPreferenceClickListener {
                    val penyimpan = PenyimpanSandi(requireContext())
                    AlertDialog.Builder(requireContext())
                        .setTitle("Hapus semua kata sandi?")
                        .setMessage(
                            "Ada ${penyimpan.jumlah} kata sandi tersimpan. " +
                                "Semuanya dihapus dari perangkat ini."
                        )
                        .setPositiveButton("Hapus") { _, _ ->
                            penyimpan.hapusSemua()
                            Toast.makeText(
                                requireContext(),
                                "Semua kata sandi dihapus", Toast.LENGTH_SHORT
                            ).show()
                        }
                        .setNegativeButton("Batal", null)
                        .show()
                    true
                }
        }
    }
}
