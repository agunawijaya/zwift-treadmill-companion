# Decisions log

Catatan keputusan yang tidak jelas dari kode atau riwayat git saja.
Format: satu bagian per keputusan, tanggal absolut, urut kronologis.

---

## 2026-08-07 — Pembersihan scaffolding scrub AdMob ID di `_setup_tmp`

**Apa:** Menghapus 66 file scaffolding dari workflow 24–25 Juli 2026 di
`E:\Applications\_setup_tmp\`, termasuk 6 lokasi yang masih menyimpan
literal AdMob unit ID mentah (5 file mentah + 1 payload ZIP yang isinya
salinan source `.kt` pre-scrub). Folder `_setup_tmp` sendiri
dipertahankan sebagai staging area lintas project; hanya isinya yang
dihapus, plus tambahan `README.txt` yang menjelaskan aturan pakai
folder itu.

**Kenapa tertinggal:** Workflow scrub 25 Juli berakhir saat repo git
dinyatakan bersih (`final-amend.log`: `FINAL: BERSIH`) tanpa step yang
menghapus workspace scaffolding-nya sendiri. Scaffolding itu — script
leak-check dengan literal ID sebagai `$needle`, log yang echo `$needle`,
CLAUDE.md pre-scrub, ZIP source pre-scrub — didesain untuk mencari ID,
jadi otomatis menyimpannya. Karena tidak dibersihkan, hasilnya:
repo bersih, tapi mesin lokal masih menyimpan 6 salinan mentah dari
literal yang justru workflow itu dibangun untuk hilangkan.

**Ditemukan oleh:** Sesi Claude Code project Digital_Policy pada
2026-08-07 saat memindahkan install Ollama ke `E:\Applications\Ollama\`
dan numpang `_setup_tmp` untuk installer sementara. Handoff ada di
`E:\Projects\Digital_Policy\prompts\ZWIFT_CLEANUP_HANDOFF.md`, jawaban
sesi ini di `ZWIFT_CLEANUP_RESPONSE.md`, dan persetujuan Ardhi di
`ZWIFT_CLEANUP_APPROVAL.md` di direktori yang sama.

**Aturan pattern yang lahir dari kejadian ini:**
Setiap workflow yang menghapus/scrub sebuah literal secret dari repo
HARUS berakhir dengan step yang menghapus scaffolding-nya sendiri —
script yang menyimpan literal sebagai `$needle`, log yang echo `$needle`,
backup pre-scrub, ZIP source pre-scrub. "Repo bersih" bukan definisi
akhir; "tidak ada salinan literal di mana pun yang tersentuh workflow"
adalah definisi akhirnya. Aturan lengkap ada di CLAUDE.md, section
"Working rules for security-sensitive workflows".
