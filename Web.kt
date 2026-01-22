package com.example.searcli

import android.graphics.Bitmap
import android.os.Bundle
import android.view.View
import android.app.DownloadManager
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import android.webkit.URLUtil
import android.view.ViewGroup
import android.webkit.*
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.button.MaterialButton
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.imageview.ShapeableImageView

class WebActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var statusBarHeight: Int = 0
    private lateinit var progressBar: ProgressBar
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var fab: FloatingActionButton

    private lateinit var panelStandard: LinearLayout
    private lateinit var panelSearch: View
    private var isMenuOpen = false

   
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private lateinit var fullscreenContainer: FrameLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN

      
        val controller = androidx.core.view.WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = true

        setContentView(R.layout.activity_web)

        
        val mainContainer = findViewById<View>(R.id.main_web_container)
        webView = findViewById(R.id.webView)
        progressBar = findViewById(R.id.progressBar)
        swipeRefresh = findViewById(R.id.swipeRefresh)

 
        panelStandard = findViewById(R.id.panel_standard)
        panelSearch = findViewById(R.id.panel_search)
        val btnMainToggle: ShapeableImageView = findViewById(R.id.btn_main_toggle)
        val btnHome: ShapeableImageView = findViewById(R.id.btn_home)
        val btnForward: ShapeableImageView = findViewById(R.id.btn_forward)
        val btnShowSearch: ShapeableImageView = findViewById(R.id.btn_show_search)
        val btnRefresh: ShapeableImageView = findViewById(R.id.btn_refresh)
        val btnCloseSearch: ShapeableImageView = findViewById(R.id.btn_close_search)
        val searchBarText = findViewById<TextView>(R.id.search_bar_text)

      
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(mainContainer) { _, windowInsets ->
            val insets = windowInsets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())

            statusBarHeight = insets.top


            val progressParams = progressBar.layoutParams as android.view.ViewGroup.MarginLayoutParams
            progressParams.topMargin = insets.top
            progressBar.layoutParams = progressParams

            windowInsets
        }






        btnMainToggle.setOnClickListener {
            if (isMenuOpen) {
                hidePanel(panelStandard)
                hidePanel(panelSearch)
            } else {
                showPanel(panelStandard)
            }
            isMenuOpen = !isMenuOpen
        }

   
        btnRefresh.setOnClickListener { webView.reload() }

        btnShowSearch.setOnClickListener {
            animateSwitch(panelStandard, panelSearch)
            searchBarText.text = webView.url 
        }


        btnForward.setOnClickListener {
            if (webView.canGoForward()) webView.goForward()
        }

      
        btnHome.setOnClickListener { finish() }

       
        btnCloseSearch.setOnClickListener {
            animateSwitch(panelSearch, panelStandard)
        }

     
        searchBarText.setOnClickListener {
            showSearchDialog(searchBarText)
        }

        fullscreenContainer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT
            )
            visibility = View.GONE
        }
        (window.decorView as android.view.ViewGroup).addView(fullscreenContainer)

   
        setupWebView()
        setupDownloadListener()
        handleIncomingUrl()
        scheduleNewsWork()


        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (customView != null) {
                    hideCustomView() 
                } else if (panelSearch.visibility == View.VISIBLE) {
                    animateSwitch(panelSearch, panelStandard) 
                } else if (webView.canGoBack()) {
                    webView.goBack() 
                } else {
                    finish()
                }
            }
        })


        val controlsContainer = findViewById<View>(R.id.controls_container)

        var isControlsVisible = true

        webView.setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
           
            if (scrollY > oldScrollY && isControlsVisible && scrollY > 100) {
                controlsContainer.animate()
                    .translationY(controlsContainer.height.toFloat() + 100f) 
                    .setDuration(300).start()
                isControlsVisible = false
            }
        
            else if (scrollY < oldScrollY && !isControlsVisible) {
                controlsContainer.animate().translationY(0f) 
                    .setDuration(300).start()
                isControlsVisible = true
            }
        }
    }

    private fun updateStatusBarIcons(view: WebView?) {
        
        view?.evaluateJavascript(
            "(function() { " + "   var bgColor = window.getComputedStyle(document.body).backgroundColor;" + "   var rgb = bgColor.match(/\\d+/g);" + "   if (!rgb) return 'light';" + "   var brightness = (parseInt(rgb[0]) * 299 + parseInt(rgb[1]) * 587 + parseInt(rgb[2]) * 114) / 1000;" + "   return (brightness < 128) ? 'dark' : 'light';" + "})();"
        ) { value ->
            val isDark = value == "\"dark\""
            val controller = androidx.core.view.WindowInsetsControllerCompat(window, window.decorView)
            controller.isAppearanceLightStatusBars = !isDark
        }
    }

    private fun setupWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            webView.isVerticalScrollBarEnabled = false
            webView.isHorizontalScrollBarEnabled = false
            loadWithOverviewMode = true
            allowContentAccess = true
            loadWithOverviewMode = true
            useWideViewPort = true
            allowFileAccess = true
            savePassword = true
            saveFormData = true
            webView.isNestedScrollingEnabled = true
            useWideViewPort = true
            standardFontFamily = "sans-serif"
            defaultFontSize = 16
            builtInZoomControls = true
            displayZoomControls = false
            setGeolocationEnabled(true)
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        }

        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.progress = newProgress
                progressBar.visibility = if (newProgress == 100) View.GONE else View.VISIBLE
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (customView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback

                webView.visibility = View.GONE
                fullscreenContainer.visibility = View.VISIBLE
                fullscreenContainer.addView(view)

                window.decorView.systemUiVisibility =
                    (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
            }

            override fun onHideCustomView() {
                hideCustomView()
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String?, callback: GeolocationPermissions.Callback?
            ) {
                callback?.invoke(origin, true, false)
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                progressBar.visibility = View.VISIBLE
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    val offlineHtml = """
            <html>
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1.0">
                    <style>
                        body { background-color: #1A1A1A; color: #fff; font-family: sans-serif; display: flex; flex-direction: column; align-items: center; justify-content: center; height: 100vh; margin: 0; }
                        h1 { font-size: 20px; }
                        p { color: #888; margin-bottom: 20px; }
                        button { background: #fff; color: #1A1A1A; border: none; padding: 10px 20px; border-radius: 20px; font-weight: bold; cursor: pointer; }
                    </style>
                </head>
                <body>
                    <h1>Упс! Нет интернета</h1>
                    <p>Проверьте подключение к сети.</p>
                    <button onclick="location.reload()">Повторить попытку</button>
                </body>
            </html>
        """.trimIndent()

                    view?.loadDataWithBaseURL(null, offlineHtml, "text/html", "UTF-8", null)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                swipeRefresh.isRefreshing = false

                val density = resources.displayMetrics.density
                val paddingTopDp = (statusBarHeight / density).toInt()

                val cssInject = """
        (function() {
            var offset = ${paddingTopDp};
            var styleId = 'edge-to-edge-fix';
            var style = document.getElementById(styleId);
            if (!style) {
                style = document.createElement('style');
                style.id = styleId;
                document.head.appendChild(style);
            }
            
            // 1. Сдвигаем основной контейнер
            style.innerHTML = 'html { margin-top: ' + offset + 'px !important; }';

            // 2. Ищем все фиксированные элементы (шапки, бары)
            var allElements = document.querySelectorAll('*');
            for (var i = 0; i < allElements.length; i++) {
                var el = allElements[i];
                var styleArr = window.getComputedStyle(el);
                var pos = styleArr.getPropertyValue('position');
                var top = styleArr.getPropertyValue('top');

                // Если элемент приклеен к самому верху (0px)
                if ((pos === 'fixed' || pos === 'sticky') && top === '0px') {
                    // Проверяем, не сдвигали ли мы его уже
                    if (!el.dataset.moved) {
                        var currentTop = parseInt(top) || 0;
                        el.style.top = (currentTop + offset) + 'px';
                        el.dataset.moved = "true"; // Помечаем, чтобы не двигать повторно
                    }
                }
            }
        })();
    """.trimIndent()

                view?.evaluateJavascript(cssInject, null)
                updateStatusBarIcons(view)
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url.toString()
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    return false
                }
                return try {
                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                    startActivity(intent)
                    true
                } catch (e: Exception) {
                    true
                }
            }
        }

        swipeRefresh.setOnRefreshListener {
     
            swipeRefresh.performHapticFeedback(
                android.view.HapticFeedbackConstants.CONFIRM,
                android.view.HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
            )
            webView.reload()
        }

        webView.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            swipeRefresh.isEnabled = (scrollY == 0)
        }
    }

    private fun scheduleNewsWork() {
        val newsRequest = PeriodicWorkRequestBuilder<NewsWorker>(
            8, TimeUnit.HOURS 
        ).setInitialDelay(1, TimeUnit.HOURS) 
            .build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "daily_news", ExistingPeriodicWorkPolicy.KEEP, 
            newsRequest
        )
    }

    private fun setupDownloadListener() {
        webView.setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
            try {
                
                val request = DownloadManager.Request(Uri.parse(url))

               
                val fileName = URLUtil.guessFileName(url, contentDisposition, mimetype)

              
                request.setMimeType(mimetype)
                request.addRequestHeader("User-Agent", userAgent)
                request.setDescription("Скачивание файла...")
                request.setTitle(fileName)
                request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)

           
                val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
                dm.enqueue(request)

                Toast.makeText(this, "Загрузка началась: $fileName", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Ошибка при скачивании: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setLightStatusBar(isLight: Boolean) {
        val windowInsetsController = ViewCompat.getWindowInsetsController(window.decorView)
      
        windowInsetsController?.isAppearanceLightStatusBars = isLight
    }

    private fun hideCustomView() {
        if (customView == null) return
        webView.visibility = View.VISIBLE
        fullscreenContainer.visibility = View.GONE
        fullscreenContainer.removeView(customView)
        customView = null
        customViewCallback?.onCustomViewHidden()

       
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
    }

    private fun handleIncomingUrl() {
        var url = intent.getStringExtra("URL_KEY")
        if (url == null && intent.action == android.content.Intent.ACTION_VIEW) {
            url = intent.dataString
        }
        webView.loadUrl(url ?: "https://www.google.com")
    }



    private fun showPanel(panel: View) {
        panel.visibility = View.VISIBLE
        panel.alpha = 0f
        panel.translationX = 100f 
        panel.animate().alpha(1f).translationX(0f) 
            .setDuration(300).start()
    }

    private fun hidePanel(panel: View) {
        panel.animate().alpha(0f).translationX(100f) 
            .setDuration(300).withEndAction { panel.visibility = View.GONE }.start()
    }

    private fun animateSwitch(from: View, to: View) {
        
        from.animate().alpha(0f).setDuration(200).withEndAction {
            from.visibility = View.GONE
            to.visibility = View.VISIBLE
            to.alpha = 0f
            to.animate().alpha(1f).setDuration(200).start()
        }.start()
    }

    
    private fun showSearchDialog(displayView: TextView) {
        val builder = android.app.AlertDialog.Builder(this)
        builder.setTitle("Введите адрес или запрос")

        val input = android.widget.EditText(this)
        input.setText(webView.url) 
        input.setSingleLine()
        builder.setView(input)

        builder.setPositiveButton("Перейти") { _, _ ->
            var query = input.text.toString().trim()
            if (query.isNotEmpty()) {
                if (!query.startsWith("http") && !query.contains(".")) {
                    query = "https://www.google.com/search?q=$query"
                } else if (!query.startsWith("http")) {
                    query = "https://$query"
                }
                webView.loadUrl(query)
                displayView.text = query
            }
        }
        builder.setNegativeButton("Отмена", null)
        builder.show()
    }

}

