package com.example.searcli

import android.content.Intent
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.widget.AutoCompleteTextView
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.net.URL
import java.text.SimpleDateFormat
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import java.util.*
import kotlin.concurrent.thread
import kotlinx.coroutines.*
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {

    private lateinit var eventsManager: EventsManager
    private lateinit var newsRecyclerView: RecyclerView

    private var isEventsActive = false
    private var isLoading = false

    private var newsPool = mutableListOf<NewsItem>()
    private var fullNewsList = mutableListOf<NewsItem>()
    private val shownNewsLinks = mutableSetOf<String>()
    private val DISPLAY_CHUNK = 10

    private val ALL_SOURCES = listOf(
        "https://habr.com/ru/rss/articles/" to "Habr",
        "https://4pda.to/feed/" to "4PDA",
        "https://3dnews.ru/news/rss/" to "3DNews",
        "https://nplus1.ru/rss" to "N+1",
        "https://lifehacker.ru/feed/" to "Лайфхакер",
        "https://vc.ru/rss/all" to "VC.ru",
        "https://www.ixbt.com/export/news.rss" to "iXBT",
        "https://tproger.ru/feed/" to "Tproger",
        "https://knife.media/feed/" to "Нож"
    )


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.BLACK
        setContentView(R.layout.activity_main)

        
        val weatherWidget = findViewById<LinearLayout>(R.id.weatherWidget)
        val currencyWidget = findViewById<LinearLayout>(R.id.currencyWidget)
        val dateWidget = findViewById<LinearLayout>(R.id.dateWidget)
        val tabNews = findViewById<TextView>(R.id.tabNews)
        val tabEvents = findViewById<TextView>(R.id.tabEvents)
        val searchEditText = findViewById<AutoCompleteTextView>(R.id.searchEditText)

        newsRecyclerView = findViewById(R.id.newsRecyclerView)

        
        newsRecyclerView.layoutManager = LinearLayoutManager(this)

        
        eventsManager = EventsManager(this)

      
        weatherWidget.setOnClickListener { openBrowser("https://www.google.com/search?q=погода") }
        currencyWidget.setOnClickListener { openBrowser("https://www.google.com/search?q=курс+доллара") }
        dateWidget.setOnClickListener { openBrowser("https://www.google.com/search?q=календарь") }



        ViewCompat.setTransitionName(searchEditText, "search_bar_transform")

        searchEditText.apply {
            isFocusable = false
            isClickable = true
            isLongClickable = false
           
            setTextIsSelectable(false)
            keyListener = null
        }

        searchEditText.setOnClickListener {
            val intent = Intent(this, SearchActivity::class.java)

            val options = ActivityOptionsCompat.makeSceneTransitionAnimation(
                this,
                searchEditText,
                ViewCompat.getTransitionName(searchEditText)!!
            )

            startActivity(intent, options.toBundle())
        }

        
        tabNews.setOnClickListener {
            if (isEventsActive) {
                isEventsActive = false
                updateTabsUI(tabNews, tabEvents)

                
                newsRecyclerView.adapter = null
                fullNewsList.clear()
                newsPool.clear()

                fetchNews(isRefresh = true)
               
                (newsRecyclerView.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(0, 0)
            }
        }

        tabEvents.setOnClickListener {
            if (!isEventsActive) {
                isEventsActive = true
                isLoading = false 
                updateTabsUI(tabEvents, tabNews)

                
                newsRecyclerView.adapter = null

                eventsManager.fetchEvents { items ->
                    runOnUiThread {
                        if (isEventsActive) {
                            val eventsAdapter = EventsAdapter(items,
                                { event -> openBrowser(event.link) },
                                { event -> addToCalendar(event) }
                            )
                            newsRecyclerView.adapter = eventsAdapter
                         
                            (newsRecyclerView.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(0, 0)
                        }
                    }
                }
            }
        }

        newsRecyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                
                if (isEventsActive) return

                if (dy > 0) {
                    val lm = recyclerView.layoutManager as LinearLayoutManager
                    val lastVisible = lm.findLastVisibleItemPosition()
                    if (!isLoading && (lastVisible >= (newsRecyclerView.adapter?.itemCount ?: 0) - 4)) {
                        fetchNews()
                    }
                }
            }
        })

       
        setupCalendar()
        fetchWeather()
        fetchFinance()
        fetchNews()

        checkNotificationPermission()
        createNotificationChannel()
    }

    
    private fun setupCalendar() {
        val dateText = findViewById<TextView>(R.id.dateText)
        val dayText = findViewById<TextView>(R.id.dayText)

        val calendar = Calendar.getInstance()
        dateText.text = calendar.get(Calendar.DAY_OF_MONTH).toString()

        val sdf = SimpleDateFormat("EEEE", Locale.getDefault())
        dayText.text = sdf.format(calendar.time).uppercase()
    }

    private fun updateTabsUI(active: TextView, inactive: TextView) {
        active.animate().alpha(1.0f).setDuration(200).start()
        inactive.animate().alpha(0.4f).setDuration(200).start()
    }





    private fun checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {

                ActivityCompat.requestPermissions(
                    this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101
                )
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Загрузки и системные"
            val descriptionText = "Уведомления о статусе работы приложения"
            val importance = android.app.NotificationManager.IMPORTANCE_DEFAULT
            val channel = android.app.NotificationChannel("DOWNLOAD_CHANNEL", name, importance).apply {
                description = descriptionText
            }
            val notificationManager: android.app.NotificationManager =
                getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun addToCalendar(event: EventItem) {
        val intent = android.content.Intent(android.content.Intent.ACTION_INSERT).apply {
            data = android.provider.CalendarContract.Events.CONTENT_URI
            putExtra(android.provider.CalendarContract.Events.TITLE, event.title)
            putExtra(android.provider.CalendarContract.Events.EVENT_LOCATION, event.location)
            putExtra(android.provider.CalendarContract.Events.DESCRIPTION, "Событие из Searcli: ${event.link}")
            putExtra(android.provider.CalendarContract.EXTRA_EVENT_ALL_DAY, true)
        }
        startActivity(intent)
    }
    private fun fetchNews(isRefresh: Boolean = false) {
        if (isLoading) return
        isLoading = true

        if (newsRecyclerView.adapter == null) {
            newsRecyclerView.adapter = NewsAdapter(fullNewsList) { item -> openBrowser(item.link) }
        }

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                if (isRefresh) {
                    newsPool.clear()
                    fullNewsList.clear()
                    shownNewsLinks.clear() 
                    withContext(Dispatchers.Main) {
                        newsRecyclerView.adapter?.notifyDataSetChanged()
                    }
                }

                

                if (newsPool.isEmpty()) {
                    
                    val randomSources = ALL_SOURCES.shuffled().take(5)

                    val allDownloaded = mutableListOf<NewsItem>()

                    for ((url, name) in randomSources) {
                        try {
                           
                            val items = loadSingleSource(url, name, 20)
                            allDownloaded.addAll(items)
                        } catch (e: Exception) {
                            android.util.Log.e("NEWS_ERR", "Ошибка загрузки $name: ${e.message}")
                            continue
                        }
                    }

                   
                    val uniqueNews = allDownloaded.shuffled().filter { newItem ->
                        !shownNewsLinks.contains(newItem.link)
                    }

                    if (uniqueNews.isNotEmpty()) {
                        newsPool.addAll(uniqueNews)
                    } else if (allDownloaded.isNotEmpty()) {
                        
                        newsPool.addAll(allDownloaded.shuffled().take(10))
                    }
                }

              
                val nextItems = newsPool.take(DISPLAY_CHUNK)
                newsPool.removeAll(nextItems)

                
                nextItems.forEach { shownNewsLinks.add(it.link) }

                withContext(Dispatchers.Main) {
                    if (nextItems.isNotEmpty()) {
                        val startPos = fullNewsList.size
                        fullNewsList.addAll(nextItems)
                        newsRecyclerView.adapter?.notifyItemRangeInserted(startPos, nextItems.size)
                    }
                    isLoading = false
                }
            } catch (e: Exception) {
                isLoading = false
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, "Ошибка обновления", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    
    private fun loadSingleSource(urlString: String, sourceName: String, limit: Int): List<NewsItem> {
        val items = mutableListOf<NewsItem>()
        try {
            val urlObj = URL(urlString)
            val connection = urlObj.openConnection() as java.net.HttpURLConnection
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 10)")

            
            val charset = if (urlString.contains("4pda"))
                java.nio.charset.Charset.forName("windows-1251")
            else Charsets.UTF_8

            val xmlText = connection.inputStream.bufferedReader(charset).use { it.readText() }
            if (xmlText.isNullOrBlank()) return emptyList()

            val doc = org.jsoup.Jsoup.parse(xmlText, "", org.jsoup.parser.Parser.xmlParser())
            val elements = doc.select("item")

            for (i in 0 until minOf(elements.size, limit)) {
                val element = elements[i]
                val title = element.select("title").text()
                val link = element.select("link").text()
                val descriptionRaw = element.select("description").text()

               S
                var imgUrl = element.select("enclosure").attr("url")
                if (imgUrl.isEmpty()) {
                    imgUrl = element.select("media|content").attr("url")
                }

                
                if (imgUrl.isEmpty()) {
                    val descHtml = org.jsoup.Jsoup.parse(descriptionRaw)
                    imgUrl = descHtml.select("img.figure__image").attr("src")
                        .ifEmpty { descHtml.select("img.tp-image__image").attr("src") }
                        .ifEmpty { descHtml.select("img").attr("src") }
                }

               
                if (imgUrl.isEmpty() && i < 5) {
                    try {
                        val articleDoc = org.jsoup.Jsoup.connect(link)
                            .userAgent("Mozilla/5.0 (Linux; Android 10)")
                            .timeout(2000) // Уменьшаем таймаут до 2 сек
                            .get()
                        imgUrl = articleDoc.select("meta[property=og:image]").attr("content")
                    } catch (e: Exception) { /* Пропускаем */ }
                }

                
                if (imgUrl.startsWith("//")) imgUrl = "https:$imgUrl"

                val description = org.jsoup.Jsoup.parse(descriptionRaw).text()

                if (title.isNotEmpty() && link.isNotEmpty()) {
                    items.add(NewsItem(title, sourceName, description, imgUrl, link))
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("Parser", "Error $sourceName: ${e.message}")
        }
        return items
    }

    private fun findImageUrl(xml: String): String {
        val regex = Regex("""https?://[^\s"'>]+\.(?:jpg|jpeg|png|webp|gif)""")
        val match = regex.find(xml)
        var img = match?.value ?: ""

        
        if (img.isEmpty() && xml.contains("4pda")) {
            val pdaMatch = Regex("""//s.4pda.to/[^\s"']+""").find(xml)
            if (pdaMatch != null) img = "https:" + pdaMatch.value
        }

        return img
    }

    private fun extractTagContent(xml: String, tag: String): String {
        return try {
            var res = xml.substringAfter("<$tag>").substringBefore("</$tag>")
            if (res.contains("<![CDATA[")) {
                res = res.substringAfter("<![CDATA[").substringBefore("]]>")
            }
            res
        } catch (e: Exception) {
            ""
        }
    }

    private fun loadOfflineNews() {
        runOnUiThread {
            val items = listOf(
                NewsItem("Ой! Новости не загрузились", "Система", "Проверьте интернет", "", "")
            )
            findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.newsRecyclerView).adapter =
                NewsAdapter(items) {}
        }
    }



    private fun fetchWeather() {
        val tempText = findViewById<TextView>(R.id.tempText)
        val cityText = findViewById<TextView>(R.id.cityText)

        thread {
            try {
               
                val locStream = URL("http://ip-api.com/json/").openStream()
                val locResponse = locStream.bufferedReader().use { it.readText() }
                val locJson = JSONObject(locResponse)

                val city = locJson.getString("city")
                val lat = locJson.getDouble("lat")
                val lon = locJson.getDouble("lon")

                
                val weatherUrl =
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current_weather=true"
                val weatherResponse = URL(weatherUrl).readText()
                val weatherJson = JSONObject(weatherResponse)
                val temp = weatherJson.getJSONObject("current_weather").getDouble("temperature")

                runOnUiThread {
                    tempText.text = "${temp.toInt()}°C"
                    cityText.text = city.uppercase()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                runOnUiThread {
                    tempText.text = "??°C"
                    cityText.text = "ОШИБКА СЕТИ"
                }
            }
        }
    }

    
    private fun fetchFinance() {
        val priceText = findViewById<TextView>(R.id.priceText)

        thread {
            try {
                val response = URL("https://api.exchangerate-api.com/v4/latest/USD").readText()
                val json = JSONObject(response)
                val rubRate = json.getJSONObject("rates").getDouble("RUB")

                runOnUiThread {
                    priceText.text = String.format("%.2f", rubRate)
                }
            } catch (e: Exception) {
                runOnUiThread { priceText.text = "00.00" }
            }
        }
    }

    private fun openBrowser(query: String) {
        val intent = Intent(this, WebActivity::class.java)
        val trimmed = query.trim()

       
        val isUrl = trimmed.contains(".") && !trimmed.contains(" ")

        val finalUrl = if (isUrl) {
            if (trimmed.startsWith("http")) trimmed else "https://$trimmed"
        } else {

            "https://www.google.com/search?q=${trimmed.replace(" ", "+")}"
        }

        intent.putExtra("URL_KEY", finalUrl)
        startActivity(intent)
    }
}
