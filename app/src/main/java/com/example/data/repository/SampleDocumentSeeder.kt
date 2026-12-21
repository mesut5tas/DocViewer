package com.example.data.repository

import com.example.data.local.DocumentDao
import com.example.data.local.DocumentEntity
import com.example.data.local.FolderDao
import com.example.data.local.FolderEntity
import com.example.data.model.CsvDocument
import com.example.data.model.DocxAlign
import com.example.data.model.DocxBlock
import com.example.data.model.DocxDocument
import com.example.data.model.DocxListType
import com.example.data.model.DocumentFormat
import com.example.data.model.EpubBook
import com.example.data.model.EpubChapter
import com.example.data.model.PptxPresentation
import com.example.data.model.PptxSlide
import com.example.data.model.SlideTheme
import com.example.data.model.XlsxCell
import com.example.data.model.XlsxSheet
import com.example.data.model.XlsxWorkbook
import com.example.engine.CsvEngine
import com.example.engine.DocxEngine
import com.example.engine.EpubEngine
import com.example.engine.PdfEngine
import com.example.engine.PptxEngine
import com.example.engine.TxtEngine
import com.example.engine.XlsxEngine
import java.io.File
import java.util.UUID

object SampleDocumentSeeder {

    suspend fun seedIfNeeded(
        docsDir: File,
        documentDao: DocumentDao,
        folderDao: FolderDao
    ) {
        docsDir.mkdirs()
        val now = System.currentTimeMillis()
        val workFolderId = folderDao.insert(FolderEntity(name = "İş / Work", colorHex = 0xFF0F4C5C))
        val readingFolderId = folderDao.insert(FolderEntity(name = "Okuma / Reading", colorHex = 0xFF7C3AED))

        // 1. Word (.docx)
        val docxFile = File(docsDir, "sample_${UUID.randomUUID()}.docx")
        DocxEngine.write(
            docxFile,
            DocxDocument(
                listOf(
                    DocxBlock.Paragraph(
                        text = "Q4 Proje Yol Haritası",
                        headingLevel = 1,
                        bold = true,
                        textColorHex = "0F4C5C"
                    ),
                    DocxBlock.Paragraph(
                        text = "Bu belge FolioDesk içinde doğrudan telefonunuzda görüntüleyip düzenleyebileceğiniz gerçek bir Word (.docx) dosyasıdır.",
                        italic = false
                    ),
                    DocxBlock.Paragraph(
                        text = "Temel Hedefler",
                        headingLevel = 2,
                        bold = true
                    ),
                    DocxBlock.Paragraph(
                        text = "Tüm belge formatlarını tek bir çevrimdışı uygulamada birleştirmek",
                        listType = DocxListType.BULLET
                    ),
                    DocxBlock.Paragraph(
                        text = "Karanlık ve sepya okuma modlarıyla göz yorgunluğunu azaltmak",
                        listType = DocxListType.BULLET
                    ),
                    DocxBlock.Paragraph(
                        text = "Cihaz içinde güvenli düzenleme ve hızlı paylaşım sunmak",
                        listType = DocxListType.BULLET,
                        highlight = true
                    ),
                    DocxBlock.Paragraph(
                        text = "Takvim Özeti",
                        headingLevel = 3,
                        bold = true,
                        align = DocxAlign.LEFT
                    ),
                    DocxBlock.Table(
                        rows = listOf(
                            listOf("Aşama", "Sorumlu", "Durum"),
                            listOf("Araştırma", "Ürün Ekibi", "Tamamlandı"),
                            listOf("Tasarım", "Tasarım Stüdyosu", "Devam Ediyor"),
                            listOf("Yayın", "Mobil Ekip", "Planlandı")
                        )
                    )
                )
            )
        )
        documentDao.insert(
            DocumentEntity(
                title = "Q4 Proje Yol Haritası",
                fileName = "Q4_Proje_Yol_Haritasi.docx",
                format = DocumentFormat.DOCX.name,
                localPath = docxFile.absolutePath,
                sizeBytes = docxFile.length(),
                folderId = workFolderId,
                isFavorite = true,
                tags = "proje,plan",
                lastOpenedAt = now - 60_000L,
                progressPercent = 0.45f,
                modifiedAt = now - 120_000L
            )
        )

        // 2. Excel (.xlsx)
        val xlsxFile = File(docsDir, "sample_${UUID.randomUUID()}.xlsx")
        val budgetCells = linkedMapOf(
            (0 to 0) to XlsxCell("Kalem", bold = true),
            (0 to 1) to XlsxCell("Adet", bold = true),
            (0 to 2) to XlsxCell("Birim Fiyat", bold = true),
            (0 to 3) to XlsxCell("Toplam", bold = true),
            (1 to 0) to XlsxCell("Bulut Sunucu"),
            (1 to 1) to XlsxCell("2"),
            (1 to 2) to XlsxCell("1250"),
            (1 to 3) to XlsxCell("=B2*C2"),
            (2 to 0) to XlsxCell("Tasarım Lisansı"),
            (2 to 1) to XlsxCell("3"),
            (2 to 2) to XlsxCell("800"),
            (2 to 3) to XlsxCell("=B3*C3"),
            (3 to 0) to XlsxCell("Test Cihazı"),
            (3 to 1) to XlsxCell("1"),
            (3 to 2) to XlsxCell("14500"),
            (3 to 3) to XlsxCell("=B4*C4"),
            (4 to 0) to XlsxCell("Genel Toplam", bold = true),
            (4 to 3) to XlsxCell("=SUM(D2:D4)", bold = true),
            (5 to 0) to XlsxCell("Ortalama", bold = true),
            (5 to 3) to XlsxCell("=AVERAGE(D2:D4)")
        )
        val notesSheet = XlsxSheet(
            name = "Özet",
            rowCount = 20,
            colCount = 8,
            cells = mapOf(
                (0 to 0) to XlsxCell("Kategori", bold = true),
                (0 to 1) to XlsxCell("Durum", bold = true),
                (1 to 0) to XlsxCell("Aylık Gider"),
                (1 to 1) to XlsxCell("Bütçe İçinde"),
                (2 to 0) to XlsxCell("İpucu"),
                (2 to 1) to XlsxCell("=IF(10>5,\"Uygun\",\"Kontrol\")")
            )
        )
        XlsxEngine.write(
            xlsxFile,
            XlsxWorkbook(
                listOf(
                    XlsxSheet(name = "Bütçe", rowCount = 22, colCount = 8, cells = budgetCells),
                    notesSheet
                )
            )
        )
        documentDao.insert(
            DocumentEntity(
                title = "Aylık Bütçe Tablosu",
                fileName = "Aylik_Butce_Tablosu.xlsx",
                format = DocumentFormat.XLSX.name,
                localPath = xlsxFile.absolutePath,
                sizeBytes = xlsxFile.length(),
                folderId = workFolderId,
                isFavorite = true,
                tags = "bütçe,finans",
                lastOpenedAt = now - 300_000L,
                progressPercent = 0.2f,
                modifiedAt = now - 300_000L
            )
        )

        // 3. PowerPoint (.pptx)
        val pptxFile = File(docsDir, "sample_${UUID.randomUUID()}.pptx")
        PptxEngine.write(
            pptxFile,
            PptxPresentation(
                listOf(
                    PptxSlide(
                        title = "FolioDesk ile Üretkenlik",
                        bullets = listOf(
                            "Tek uygulamada 8 belge formatı",
                            "Tamamen çevrimdışı ve gizlilik odaklı",
                            "Göz dostu karanlık ve sepya modlar"
                        ),
                        notes = "Açılış slaytında uygulamanın hız ve gizlilik avantajını vurgula.",
                        theme = SlideTheme.OCEAN
                    ),
                    PptxSlide(
                        title = "Desteklenen Uzantılar",
                        bullets = listOf(
                            "Word (.docx), Excel (.xlsx), PowerPoint (.pptx)",
                            "PDF (.pdf) — çizim ve not işaretleme ile",
                            "EPUB, TXT, CSV ve Markdown (.md)"
                        ),
                        notes = "CSV için Türkçe noktalı virgül desteğini belirt.",
                        theme = SlideTheme.CLASSIC
                    ),
                    PptxSlide(
                        title = "Sonraki Adımlar",
                        bullets = listOf(
                            "Kendi belgelerinizi cihazdan içe aktarın",
                            "Klasörlerle düzenleyin ve favorilere ekleyin",
                            "Düzenlediğiniz dosyaları tek dokunuşla paylaşın"
                        ),
                        notes = "Soru-cevap bölümüne geç.",
                        theme = SlideTheme.FOREST
                    )
                )
            )
        )
        documentDao.insert(
            DocumentEntity(
                title = "FolioDesk Tanıtım Sunumu",
                fileName = "FolioDesk_Tanitim.pptx",
                format = DocumentFormat.PPTX.name,
                localPath = pptxFile.absolutePath,
                sizeBytes = pptxFile.length(),
                folderId = workFolderId,
                tags = "sunum,demo",
                modifiedAt = now - 600_000L
            )
        )

        // 4. PDF (.pdf)
        val pdfFile = File(docsDir, "sample_${UUID.randomUUID()}.pdf")
        PdfEngine.createTextPdf(
            outputFile = pdfFile,
            title = "Mobil Okuma ve İşaretleme Rehberi",
            bodyText = """
                FolioDesk PDF Okuyucu ve İşaretleme Aracı, belgelerinizi internetsiz ortamda yüksek netlikle görüntülemenizi ve doğrudan üzerinde çalışmanızı sağlar.

                1. Göz Dostu Karanlık Mod
                Gece okurken sağ üst menüden veya Ayarlar bölümünden Koyu veya AMOLED modunu seçtiğinizde PDF sayfaları akıllı renk ters çevirme filtresiyle yumuşatılır. Orijinal dosyanız değişmez.

                2. Zengin İşaretleme Araçları
                • Kalem: Önemli cümlelerin altını serbestçe çizin.
                • Fosforlu Kalem: Paragrafları yarı saydam renkle vurgulayın.
                • Kutu: Tablo veya önemli bölümleri çerçeve içine alın.
                • Yapışkan Not: Sayfanın istediğiniz noktasına hatırlatma ekleyin.

                3. İşaretlenmiş PDF Dışa Aktarma
                Yaptığınız tüm çizimler ve notlar yerel veritabanında saklanır. Dilerseniz üst menüden "İşaretli PDF Aktar" seçeneğiyle tüm çizimlerinizi yeni bir PDF dosyasına gömerek paylaşabilirsiniz.

                4. Gizlilik ve Hız
                Belgeleriniz asla uzak bir sunucuya yüklenmez. Tüm okuma, düzenleme ve paylaşım işlemleri yalnızca telefonunuzda gerçekleşir.
            """.trimIndent()
        )
        documentDao.insert(
            DocumentEntity(
                title = "Okuma ve İşaretleme Rehberi",
                fileName = "Okuma_Rehberi.pdf",
                format = DocumentFormat.PDF.name,
                localPath = pdfFile.absolutePath,
                sizeBytes = pdfFile.length(),
                folderId = readingFolderId,
                isFavorite = true,
                tags = "rehber,pdf",
                lastOpenedAt = now - 15_000L,
                progressPercent = 0.6f,
                modifiedAt = now - 900_000L
            )
        )

        // 5. EPUB (.epub)
        val epubFile = File(docsDir, "sample_${UUID.randomUUID()}.epub")
        EpubEngine.write(
            epubFile,
            EpubBook(
                title = "Sessiz Masanın Notları",
                author = "Deneme Kolektifi",
                language = "tr",
                chapters = listOf(
                    EpubChapter(
                        href = "OEBPS/ch1.xhtml",
                        title = "Bölüm 1: Dijital Sadelik",
                        text = """
                            Sabahın erken saatlerinde masanın üzerinde yalnızca açık bir defter ve sıcak bir kahve fincanı duruyordu. Bildirimlerin sustuğu bu kısa aralıkta insanın dikkati kendiliğinden berraklaşır.

                            Telefonumuzda okuduğumuz belgeler de aynı sakinliği hak eder. Ekranın köşelerinden gözümüze çarpan gereksiz düğmeler yerine yalnızca metne odaklanabilmek, okuma zevkini bütünüyle değiştirir.

                            Sepya tonları akşam saatlerinde mavi ışığı yumuşatırken, AMOLED gece modu karanlık odalarda göz kamaşmasını önler.
                        """.trimIndent()
                    ),
                    EpubChapter(
                        href = "OEBPS/ch2.xhtml",
                        title = "Bölüm 2: Not Alma Sanatı",
                        text = """
                            İyi bir okuyucu yalnızca sayfa çevirmez; okuduklarını kendi cümleleriyle yeniden kurar. Bölüm sonlarına eklenen kısa notlar, aylar sonra kitaba döndüğünüzde düşüncelerinizi yeniden canlandırır.

                            FolioDesk ile her bölüme kişisel notlar ekleyebilir, hatta doğrudan bölüm metinlerini düzenleyerek kendi çalışma sürümünüzü saklayabilirsiniz.
                        """.trimIndent()
                    ),
                    EpubChapter(
                        href = "OEBPS/ch3.xhtml",
                        title = "Bölüm 3: Çevrimdışı Özgürlük",
                        text = """
                            Uzun bir tren yolculuğunda veya internetin çekmediği bir sahil kasabasında tüm kütüphanenizin cebinizde olması gerçek bir özgürlüktür. Hiçbir bulut aboneliğine bağlı kalmadan belgeleriniz her an elinizin altındadır.
                        """.trimIndent()
                    )
                )
            )
        )
        documentDao.insert(
            DocumentEntity(
                title = "Sessiz Masanın Notları",
                fileName = "Sessiz_Masanin_Notlari.epub",
                format = DocumentFormat.EPUB.name,
                localPath = epubFile.absolutePath,
                sizeBytes = epubFile.length(),
                folderId = readingFolderId,
                tags = "kitap,deneme",
                modifiedAt = now - 1_200_000L
            )
        )

        // 6. Markdown (.md)
        val mdFile = File(docsDir, "sample_${UUID.randomUUID()}.md")
        TxtEngine.write(
            mdFile,
            """
                # Haftalık Çalışma Notları

                FolioDesk **Markdown** editöründe hem *canlı yazım* hem de şık önizleme modunu kullanabilirsiniz.

                ## Yapılacaklar Listesi
                - [x] Çevrimdışı belge motorlarını kur
                - [x] 4 okuma modunu tüm belgelerde etkinleştir
                - [ ] Sunum notlarını son kez gözden geçir
                - [ ] Bütçe tablosunu ekip ile paylaş

                > İyi düzenlenmiş notlar, zamanın en değerli yatırımıdır.

                ## Format Karşılaştırması
                | Format | Okuma | Düzenleme |
                | --- | --- | --- |
                | DOCX | Var | Zengin Metin + Tablo |
                | XLSX | Var | Hücre + Formül |
                | PDF | Var | Çizim + Not + Aktarım |
                | MD | Var | Önizleme + Checklist |

                ```kotlin
                fun greet(name: String) = "Merhaba, ${'$'}name!"
                ```
            """.trimIndent()
        )
        documentDao.insert(
            DocumentEntity(
                title = "Haftalık Çalışma Notları",
                fileName = "Haftalik_Calisma_Notlari.md",
                format = DocumentFormat.MD.name,
                localPath = mdFile.absolutePath,
                sizeBytes = mdFile.length(),
                folderId = workFolderId,
                tags = "markdown,notlar",
                modifiedAt = now - 1_500_000L
            )
        )

        // 7. CSV (.csv)
        val csvFile = File(docsDir, "sample_${UUID.randomUUID()}.csv")
        CsvEngine.write(
            csvFile,
            CsvDocument(
                delimiter = ';',
                hasHeader = true,
                rows = listOf(
                    listOf("Ürün", "Kategori", "Stok", "Fiyat (TL)"),
                    listOf("Defter A5", "Kırtasiye", "42", "185"),
                    listOf("Dolma Kalem", "Yazım", "15", "640"),
                    listOf("Masa Lambası", "Aydınlatma", "8", "1290"),
                    listOf("Kitap Ayracı", "Aksesuar", "120", "45"),
                    listOf("Deri Dosya", "Ofis", "19", "520")
                )
            )
        )
        documentDao.insert(
            DocumentEntity(
                title = "Envanter Listesi",
                fileName = "Envanter_Listesi.csv",
                format = DocumentFormat.CSV.name,
                localPath = csvFile.absolutePath,
                sizeBytes = csvFile.length(),
                folderId = workFolderId,
                tags = "veri,csv",
                modifiedAt = now - 1_800_000L
            )
        )

        // 8. TXT (.txt)
        val txtFile = File(docsDir, "sample_${UUID.randomUUID()}.txt")
        TxtEngine.write(
            txtFile,
            """
                Hızlı Toplantı Notu — 21 Aralık

                Katılımcılar: Ürün, Tasarım, Mühendislik

                Özet:
                1. Tüm 8 belge formatı yerel motorlarla çevrimdışı desteklenecek.
                2. Türkçe ve İngilizce dil geçişi yeniden başlatma gerektirmeden çalışacak.
                3. PDF dosyalarında karanlık mod filtresi ve çizim araçları sunulacak.
                4. Belgeler yalnızca cihazda tutulacak ve FileProvider ile güvenle paylaşılacak.

                Aksiyonlar:
                - Kullanıcı geri bildirimlerini bir hafta sonra topla.
                - Büyük dosya performansını takip et.
            """.trimIndent()
        )
        documentDao.insert(
            DocumentEntity(
                title = "Hızlı Toplantı Notu",
                fileName = "Hizli_Toplanti_Notu.txt",
                format = DocumentFormat.TXT.name,
                localPath = txtFile.absolutePath,
                sizeBytes = txtFile.length(),
                folderId = readingFolderId,
                tags = "toplantı,not",
                modifiedAt = now - 2_100_000L
            )
        )
    }
}
