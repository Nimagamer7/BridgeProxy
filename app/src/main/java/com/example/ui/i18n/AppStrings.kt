package com.example.ui.i18n

import com.example.model.AppLanguage
import java.util.Locale

data class AppStrings(
    val isRtl: Boolean,
    val appName: String,
    val appTagline: String,
    // Navigation
    val tabHub: String,
    val tabDevices: String,
    val tabGuide: String,
    val tabSettings: String,
    // Status
    val statusRunning: String,
    val statusStarting: String,
    val statusStopped: String,
    val tapToStart: String,
    val tapToStop: String,
    val vpnActive: String,
    val vpnInactive: String,
    val vpnWarningBanner: String,
    val hotspotWarningBanner: String,
    val wifiWarningBanner: String,
    // Modes
    val shareModeTitle: String,
    val modeHotspot: String,
    val modeHotspotSub: String,
    val modeWifi: String,
    val modeWifiSub: String,
    val modeLocalAp: String,
    val modeLocalApSub: String,
    val openHotspotSettings: String,
    val openWifiSettings: String,
    val startLocalAp: String,
    val stopLocalAp: String,
    val startingLocalAp: String,
    val localApSsidLabel: String,
    val localApPasswordLabel: String,
    val localApShowQr: String,
    val permissionNeededLocalAp: String,
    // Connection card
    val connectionDetailsTitle: String,
    val ipAddressLabel: String,
    val httpProxyLabel: String,
    val socksProxyLabel: String,
    val pacUrlLabel: String,
    val authBadge: String,
    val disabledLabel: String,
    val copiedToast: String,
    val shareSettings: String,
    val showQr: String,
    val qrTitlePac: String,
    val qrTitleSocks: String,
    val qrTitleWifi: String,
    val qrSubtitlePac: String,
    val qrSubtitleSocks: String,
    val qrSubtitleWifi: String,
    val close: String,
    val copy: String,
    // Telemetry
    val liveThroughput: String,
    val downloadLabel: String,
    val uploadLabel: String,
    val totalDownLabel: String,
    val totalUpLabel: String,
    val activeConnsLabel: String,
    val requestsLabel: String,
    val uptimeLabel: String,
    val detectedInterfaces: String,
    val noInterfacesFound: String,
    val refreshNetwork: String,
    // Devices & Logs
    val devicesTitle: String,
    val connectedDevicesSection: String,
    val liveLogsSection: String,
    val noClientsTitle: String,
    val noClientsBody: String,
    val noLogsTitle: String,
    val noLogsBody: String,
    val clearLogs: String,
    val pauseLogs: String,
    val resumeLogs: String,
    val activeNow: String,
    val requestsCountFmt: (Long) -> String,
    // Guide
    val guideTitle: String,
    val guideIntro: String,
    val guideAndroid: String,
    val guideIos: String,
    val guideWindows: String,
    val guideMac: String,
    val guideConsole: String,
    val guideAndroidSteps: (ip: String, httpPort: Int, pacUrl: String, auth: Boolean) -> List<String>,
    val guideIosSteps: (ip: String, httpPort: Int, pacUrl: String, auth: Boolean) -> List<String>,
    val guideWindowsSteps: (ip: String, httpPort: Int, pacUrl: String, socksPort: Int) -> List<String>,
    val guideMacSteps: (ip: String, httpPort: Int, pacUrl: String, socksPort: Int) -> List<String>,
    val guideConsoleSteps: (ip: String, httpPort: Int) -> List<String>,
    val guideTipTitle: String,
    val guideTipBody: String,
    // Settings
    val settingsTitle: String,
    val sectionServers: String,
    val httpEnabledTitle: String,
    val httpEnabledSub: String,
    val httpPortTitle: String,
    val socksEnabledTitle: String,
    val socksEnabledSub: String,
    val socksPortTitle: String,
    val invalidPortError: String,
    val samePortError: String,
    val sectionSecurity: String,
    val authTitle: String,
    val authSub: String,
    val usernameLabel: String,
    val passwordLabel: String,
    val bindAllTitle: String,
    val bindAllSub: String,
    val sectionSystem: String,
    val keepAwakeTitle: String,
    val keepAwakeSub: String,
    val languageTitle: String,
    val themeTitle: String,
    val themeDark: String,
    val themeLight: String,
    val themeSystem: String,
    val restartRequiredHint: String,
    val applyAndRestart: String,
    val save: String,
    val cancel: String,
    val needAtLeastOneProxy: String,
    val startFailedPrefix: String,
    val aboutCardTitle: String,
    val aboutCardBody: String,
    val notificationSubtextFmt: (ip: String, port: Int, clients: Int) -> String,
    val stopActionLabel: String,
    val testProxy: String,
    val testingProxy: String,
    val wifiIsolationNote: String,
    val tapInterfaceHint: String,
    val bindWarningSingleIp: String
)

fun stringsFor(language: AppLanguage): AppStrings = when (language) {
    AppLanguage.FA -> PersianStrings
    AppLanguage.EN -> EnglishStrings
}

val PersianStrings = AppStrings(
    isRtl = true,
    appName = "Bridge Proxy",
    appTagline = "اشتراک‌گذاری VPN روی هات‌اسپات و وای‌فای",
    tabHub = "اتصال",
    tabDevices = "دستگاه‌ها",
    tabGuide = "راهنما",
    tabSettings = "تنظیمات",
    statusRunning = "در حال اشتراک‌گذاری",
    statusStarting = "در حال راه‌اندازی…",
    statusStopped = "آماده اتصال",
    tapToStart = "برای شروع ضربه بزنید",
    tapToStop = "برای توقف ضربه بزنید",
    vpnActive = "VPN متصل است",
    vpnInactive = "VPN شناسایی نشد",
    vpnWarningBanner = "هنوز هیچ VPN فعالی روی گوشی شناسایی نشده. اول VPN خود را روشن کنید تا ترافیک دستگاه‌های دیگر از طریق آن عبور کند.",
    hotspotWarningBanner = "هات‌اسپات گوشی خاموش به نظر می‌رسد. از دکمه زیر هات‌اسپات را روشن کنید و دستگاه دوم را به آن وصل نمایید.",
    wifiWarningBanner = "به هیچ شبکه وای‌فای متصل نیستید. برای حالت وای‌فای مشترک، هر دو دستگاه باید به یک مودم یا وای‌فای وصل باشند.",
    shareModeTitle = "روش اشتراک‌گذاری",
    modeHotspot = "هات‌اسپات گوشی",
    modeHotspotSub = "ترافیک دستگاه‌های متصل به هات‌اسپات",
    modeWifi = "وای‌فای مشترک",
    modeWifiSub = "بین دو دستگاه در یک شبکه وای‌فای",
    modeLocalAp = "وای‌فای مستقیم",
    modeLocalApSub = "ایجاد هات‌اسپات داخلی بدون قطع وای‌فای",
    openHotspotSettings = "تنظیمات هات‌اسپات",
    openWifiSettings = "تنظیمات وای‌فای",
    startLocalAp = "روشن کردن هات‌اسپات داخلی",
    stopLocalAp = "خاموش کردن هات‌اسپات داخلی",
    startingLocalAp = "در حال ساخت شبکه…",
    localApSsidLabel = "نام شبکه (SSID)",
    localApPasswordLabel = "رمز عبور",
    localApShowQr = "QR وای‌فای",
    permissionNeededLocalAp = "برای ساخت هات‌اسپات داخلی، اجازه دسترسی به دستگاه‌های اطراف (Wi-Fi) لازم است.",
    connectionDetailsTitle = "مشخصات اتصال دستگاه دوم",
    ipAddressLabel = "آدرس IP سرور",
    httpProxyLabel = "پروکسی HTTP / HTTPS",
    socksProxyLabel = "پروکسی SOCKS5",
    pacUrlLabel = "لینک تنظیم خودکار (PAC)",
    authBadge = "با رمز عبور",
    disabledLabel = "غیرفعال",
    copiedToast = "کپی شد",
    shareSettings = "اشتراک‌گذاری",
    showQr = "کد QR",
    qrTitlePac = "کد QR تنظیم خودکار (PAC)",
    qrTitleSocks = "کد QR پروکسی SOCKS5",
    qrTitleWifi = "کد QR اتصال به وای‌فای",
    qrSubtitlePac = "لینک فایل PAC را روی دستگاه دوم اسکن یا کپی کنید.",
    qrSubtitleSocks = "آدرس SOCKS5 برای برنامه‌هایی که از آن پشتیبانی می‌کنند.",
    qrSubtitleWifi = "با دوربین گوشی دوم اسکن کنید تا مستقیم به شبکه متصل شود.",
    close = "بستن",
    copy = "کپی",
    liveThroughput = "سرعت لحظه‌ای و مصرف",
    downloadLabel = "دریافت",
    uploadLabel = "ارسال",
    totalDownLabel = "کل دریافت",
    totalUpLabel = "کل ارسال",
    activeConnsLabel = "اتصال فعال",
    requestsLabel = "درخواست‌ها",
    uptimeLabel = "مدت فعال بودن",
    detectedInterfaces = "آدرس‌های شبکه شناسایی‌شده",
    noInterfacesFound = "هیچ رابط شبکه فعالی پیدا نشد.",
    refreshNetwork = "بروزرسانی",
    devicesTitle = "دستگاه‌ها و گزارش زنده",
    connectedDevicesSection = "دستگاه‌های متصل",
    liveLogsSection = "گزارش اتصالات زنده",
    noClientsTitle = "هنوز دستگاهی متصل نشده",
    noClientsBody = "پس از تنظیم پروکسی روی گوشی، لپ‌تاپ یا کنسول دیگر، IP و مصرف آن اینجا نمایش داده می‌شود.",
    noLogsTitle = "گزارشی ثبت نشده است",
    noLogsBody = "با شروع سرویس و عبور ترافیک از پروکسی، درخواست‌های HTTP و تونل‌های HTTPS اینجا ظاهر می‌شوند.",
    clearLogs = "پاک‌سازی",
    pauseLogs = "توقف موقت",
    resumeLogs = "ادامه",
    activeNow = "فعال",
    requestsCountFmt = { "$it درخواست" },
    guideTitle = "راهنمای اتصال سریع",
    guideIntro = "آدرس‌های زیر بر اساس شبکه فعلی شما به صورت زنده نمایش داده می‌شوند:",
    guideAndroid = "اندروید",
    guideIos = "آیفون / آیپد",
    guideWindows = "ویندوز",
    guideMac = "مک (macOS)",
    guideConsole = "کنسول / تلویزیون هوشمند",
    guideAndroidSteps = { ip, httpPort, pacUrl, auth ->
        buildList {
            add("دستگاه دوم را به همان هات‌اسپات یا وای‌فای متصل کنید.")
            add("وارد تنظیمات Wi-Fi شوید و روی آیکون تنظیمات شبکه متصل بزنید.")
            add("گزینه Proxy را روی Manual قرار دهید.")
            add("Hostname را برابر $ip و Port را برابر $httpPort وارد کرده و ذخیره کنید.")
            add("یا در حالت Auto-Config آدرس زیر را بگذارید: $pacUrl")
            if (auth) add("هنگام باز کردن مرورگر، نام کاربری و رمز عبور تعریف‌شده را وارد نمایید.")
        }
    },
    guideIosSteps = { ip, httpPort, pacUrl, auth ->
        buildList {
            add("آیفون را به هات‌اسپات یا وای‌فای این گوشی وصل کنید.")
            add("به Settings > Wi-Fi بروید و روی آیکون (i) کنار شبکه بزنید.")
            add("به پایین اسکرول کرده و Configure Proxy را انتخاب کنید.")
            add("حالت Manual را بزنید: Server = $ip و Port = $httpPort")
            add("یا حالت Automatic را زده و این لینک را قرار دهید: $pacUrl")
            if (auth) add("گزینه Authentication را روشن کنید و نام کاربری/رمز عبور را وارد کنید.")
        }
    },
    guideWindowsSteps = { ip, httpPort, pacUrl, socksPort ->
        listOf(
            "لپ‌تاپ را به هات‌اسپات یا وای‌فای مشترک متصل کنید.",
            "مسیر Settings > Network & internet > Proxy را باز کنید.",
            "در بخش Manual proxy setup روی Edit بزنید و Use a proxy server را روشن کنید.",
            "آدرس: $ip  |  پورت: $httpPort و دکمه Save را بزنید.",
            "برای تنظیم خودکار: Use setup script را روشن و $pacUrl را وارد کنید.",
            "برای مرورگرها یا ابزارهای SOCKS5 از آدرس $ip:$socksPort استفاده کنید."
        )
    },
    guideMacSteps = { ip, httpPort, pacUrl, socksPort ->
        listOf(
            "به System Settings > Wi-Fi بروید و روی Details شبکه متصل کلیک کنید.",
            "بخش Proxies را باز کنید.",
            "گزینه‌های Web proxy (HTTP) و Secure web proxy (HTTPS) را روشن کرده و $ip با پورت $httpPort را بزنید.",
            "یا گزینه Auto proxy configuration را با آدرس $pacUrl فعال نمایید.",
            "برای SOCKS proxy نیز می‌توانید از $ip:$socksPort استفاده کنید."
        )
    },
    guideConsoleSteps = { ip, httpPort ->
        listOf(
            "کنسول (PS4/PS5) یا تلویزیون را به هات‌اسپات/وای‌فای وصل کنید.",
            "در تنظیمات شبکه به بخش Custom / Advanced بروید.",
            "در مرحله Proxy Server گزینه Use را انتخاب کنید.",
            "آدرس سرور: $ip  و پورت: $httpPort را وارد و ذخیره کنید.",
            "توجه: در صورت فعال بودن رمز عبور پروکسی، برای کنسول‌ها بهتر است آن را موقتاً خاموش کنید."
        )
    },
    guideTipTitle = "چرا از پروکسی استفاده می‌شود؟",
    guideTipBody = "در اندروید بدون روت، سیستم‌عامل اجازه ارسال مستقیم ترافیک هات‌اسپات از تونل VPN را نمی‌دهد. Bridge Proxy یک پروکسی داخلی روی گوشی می‌سازد تا ترافیک دستگاه دوم مستقیماً از طریق VPN فعال گوشی عبور کند.",
    settingsTitle = "تنظیمات پروکسی",
    sectionServers = "سرورهای پروکسی",
    httpEnabledTitle = "سرور HTTP / HTTPS و PAC",
    httpEnabledSub = "پشتیبانی‌شده توسط اندروید، آیفون، ویندوز، مک و کنسول‌ها",
    httpPortTitle = "پورت HTTP",
    socksEnabledTitle = "سرور SOCKS5",
    socksEnabledSub = "مناسب برای تلگرام، ابزارهای خط فرمان و برنامه‌های پیشرفته",
    socksPortTitle = "پورت SOCKS5",
    invalidPortError = "پورت باید بین 1024 تا 65535 باشد.",
    samePortError = "پورت HTTP و SOCKS5 نمی‌توانند یکسان باشند.",
    sectionSecurity = "امنیت و شبکه",
    authTitle = "احراز هویت (نام کاربری و رمز)",
    authSub = "جلوگیری از استفاده سایر افراد در وای‌فای عمومی",
    usernameLabel = "نام کاربری",
    passwordLabel = "رمز عبور",
    bindAllTitle = "گوش دادن روی همه رابط‌ها (0.0.0.0)",
    bindAllSub = "پیشنهاد می‌شود تا هات‌اسپات، وای‌فای و USB همگی هم‌زمان کار کنند",
    sectionSystem = "سیستم و ظاهر",
    keepAwakeTitle = "جلوگیری از خواب پردازنده",
    keepAwakeSub = "برای قطع نشدن ارتباط هنگام خاموش بودن صفحه‌نمایش",
    languageTitle = "زبان برنامه",
    themeTitle = "پوسته ظاهری",
    themeDark = "تاریک",
    themeLight = "روشن",
    themeSystem = "سیستم",
    restartRequiredHint = "تغییر پورت یا رمز عبور پس از راه‌اندازی مجدد سرویس اعمال می‌شود.",
    applyAndRestart = "اعمال و راه‌اندازی مجدد",
    save = "ذخیره",
    cancel = "انصراف",
    needAtLeastOneProxy = "حداقل یکی از سرورهای HTTP یا SOCKS5 باید فعال باشد.",
    startFailedPrefix = "خطا در شروع سرور: ",
    aboutCardTitle = "نکته مهم درباره DNS و تماس‌های صوتی",
    aboutCardBody = "پروکسی HTTP/HTTPS و SOCKS5 تقریباً تمام ترافیک وب، مرورگرها و اپلیکیشن‌ها را از طریق VPN منتقل می‌کند. در آدرس زیر نیز اگر دستگاه دوم فقط IP:Port را در مرورگر باز کند، صفحه راهنمای مستقیم نمایش داده می‌شود.",
    notificationSubtextFmt = { ip, port, clients -> "$ip:$port  •  $clients دستگاه" },
    stopActionLabel = "توقف",
    testProxy = "تست اتصال پروکسی",
    testingProxy = "در حال تست…",
    wifiIsolationNote = "اگر در وای‌فای مشترک گوشی دوم وصل می‌شود ولی اینترنت ندارد، ممکن است AP Isolation روی مودم فعال باشد یا VPN در حال قطع شدن باشد.",
    tapInterfaceHint = "برای انتخاب دستی IP روی هر رابط شبکه بزنید:",
    bindWarningSingleIp = "گوش دادن روی همه رابط‌ها (0.0.0.0) خاموش است؛ برای کارکرد هم‌زمان هات‌اسپات و وای‌فای آن را در تنظیمات روشن کنید."
)

val EnglishStrings = AppStrings(
    isRtl = false,
    appName = "Bridge Proxy",
    appTagline = "Share VPN over Hotspot & Wi-Fi",
    tabHub = "Connect",
    tabDevices = "Devices",
    tabGuide = "Guide",
    tabSettings = "Settings",
    statusRunning = "Sharing Active",
    statusStarting = "Starting…",
    statusStopped = "Ready to Share",
    tapToStart = "Tap to start proxy",
    tapToStop = "Tap to stop proxy",
    vpnActive = "VPN Connected",
    vpnInactive = "No VPN Detected",
    vpnWarningBanner = "No active VPN interface detected. Turn on your VPN app first so client traffic routes through it.",
    hotspotWarningBanner = "Hotspot appears to be off. Enable your phone's hotspot and connect the other device to it.",
    wifiWarningBanner = "Not connected to Wi-Fi. For shared Wi-Fi mode, connect both devices to the same router.",
    shareModeTitle = "Sharing Mode",
    modeHotspot = "Phone Hotspot",
    modeHotspotSub = "Share with devices on your hotspot",
    modeWifi = "Shared Wi-Fi",
    modeWifiSub = "Between devices on the same Wi-Fi",
    modeLocalAp = "Wi-Fi Direct AP",
    modeLocalApSub = "Create a local AP while keeping Wi-Fi on",
    openHotspotSettings = "Hotspot Settings",
    openWifiSettings = "Wi-Fi Settings",
    startLocalAp = "Start Local Hotspot",
    stopLocalAp = "Stop Local Hotspot",
    startingLocalAp = "Creating network…",
    localApSsidLabel = "Network Name (SSID)",
    localApPasswordLabel = "Password",
    localApShowQr = "Wi-Fi QR",
    permissionNeededLocalAp = "Nearby Wi-Fi permission is required to start a local hotspot.",
    connectionDetailsTitle = "Client Connection Details",
    ipAddressLabel = "Server IP",
    httpProxyLabel = "HTTP / HTTPS Proxy",
    socksProxyLabel = "SOCKS5 Proxy",
    pacUrlLabel = "Auto-Config (PAC) URL",
    authBadge = "Auth On",
    disabledLabel = "Disabled",
    copiedToast = "Copied",
    shareSettings = "Share",
    showQr = "QR Code",
    qrTitlePac = "PAC Auto-Config QR",
    qrTitleSocks = "SOCKS5 Proxy QR",
    qrTitleWifi = "Wi-Fi Join QR",
    qrSubtitlePac = "Scan or copy this auto-config link on the second device.",
    qrSubtitleSocks = "SOCKS5 endpoint for apps supporting SOCKS proxies.",
    qrSubtitleWifi = "Scan with the second phone's camera to join directly.",
    close = "Close",
    copy = "Copy",
    liveThroughput = "Live Throughput & Totals",
    downloadLabel = "Download",
    uploadLabel = "Upload",
    totalDownLabel = "Total Down",
    totalUpLabel = "Total Up",
    activeConnsLabel = "Active",
    requestsLabel = "Requests",
    uptimeLabel = "Uptime",
    detectedInterfaces = "Detected Network Interfaces",
    noInterfacesFound = "No active network interfaces found.",
    refreshNetwork = "Refresh",
    devicesTitle = "Devices & Live Logs",
    connectedDevicesSection = "Connected Clients",
    liveLogsSection = "Live Connection Log",
    noClientsTitle = "No devices connected yet",
    noClientsBody = "Once another phone, laptop, or console routes through this proxy, its IP and usage will appear here.",
    noLogsTitle = "No requests logged yet",
    noLogsBody = "Start the proxy and browse from a connected device to monitor live HTTP and HTTPS tunnels.",
    clearLogs = "Clear",
    pauseLogs = "Pause",
    resumeLogs = "Resume",
    activeNow = "Active",
    requestsCountFmt = { "$it req" },
    guideTitle = "Quick Setup Guide",
    guideIntro = "The instructions below use your live detected IP address and ports:",
    guideAndroid = "Android",
    guideIos = "iPhone / iPad",
    guideWindows = "Windows",
    guideMac = "macOS",
    guideConsole = "Console / Smart TV",
    guideAndroidSteps = { ip, httpPort, pacUrl, auth ->
        buildList {
            add("Connect the second device to your hotspot or shared Wi-Fi.")
            add("Open Wi-Fi settings and tap the settings gear for the connected network.")
            add("Set Proxy to Manual.")
            add("Enter Hostname: $ip and Port: $httpPort, then save.")
            add("Or select Auto-Config and enter: $pacUrl")
            if (auth) add("Enter your configured username and password when prompted.")
        }
    },
    guideIosSteps = { ip, httpPort, pacUrl, auth ->
        buildList {
            add("Join this phone's hotspot or shared Wi-Fi network.")
            add("Go to Settings > Wi-Fi and tap the (i) icon next to the network.")
            add("Scroll down and tap Configure Proxy.")
            add("Choose Manual: Server = $ip and Port = $httpPort.")
            add("Or choose Automatic and enter: $pacUrl")
            if (auth) add("Enable Authentication and fill in your username and password.")
        }
    },
    guideWindowsSteps = { ip, httpPort, pacUrl, socksPort ->
        listOf(
            "Connect your PC to the hotspot or shared Wi-Fi.",
            "Open Settings > Network & internet > Proxy.",
            "Under Manual proxy setup, click Edit and toggle Use a proxy server on.",
            "Address: $ip  |  Port: $httpPort, then click Save.",
            "For auto-config, toggle Use setup script and enter: $pacUrl",
            "For SOCKS5-aware apps, use $ip:$socksPort."
        )
    },
    guideMacSteps = { ip, httpPort, pacUrl, socksPort ->
        listOf(
            "Open System Settings > Wi-Fi and click Details on your network.",
            "Select the Proxies tab.",
            "Enable Web proxy (HTTP) and Secure web proxy (HTTPS): $ip:$httpPort.",
            "Or enable Auto proxy configuration with: $pacUrl",
            "SOCKS5 proxy is also available at $ip:$socksPort."
        )
    },
    guideConsoleSteps = { ip, httpPort ->
        listOf(
            "Connect your console (PS4/PS5) or Smart TV to the hotspot or Wi-Fi.",
            "Go to Network settings and choose Custom / Advanced setup.",
            "At Proxy Server, choose Use.",
            "Server Address: $ip  |  Port: $httpPort, then save.",
            "Note: consoles handle proxies best when authentication is turned off."
        )
    },
    guideTipTitle = "Why proxy forwarding?",
    guideTipBody = "Without root, Android prevents hotspot tethering from bypassing the VPN tunnel directly. Bridge Proxy runs a lightweight local proxy so connected devices send their traffic through your phone's active VPN.",
    settingsTitle = "Proxy Settings",
    sectionServers = "Proxy Servers",
    httpEnabledTitle = "HTTP / HTTPS & PAC Server",
    httpEnabledSub = "Works with Android, iOS, Windows, macOS & consoles",
    httpPortTitle = "HTTP Port",
    socksEnabledTitle = "SOCKS5 Server",
    socksEnabledSub = "Best for messaging apps, CLI tools & SOCKS clients",
    socksPortTitle = "SOCKS5 Port",
    invalidPortError = "Port must be between 1024 and 65535.",
    samePortError = "HTTP and SOCKS5 ports cannot be identical.",
    sectionSecurity = "Security & Network",
    authTitle = "Authentication (User / Pass)",
    authSub = "Protect your proxy on shared Wi-Fi networks",
    usernameLabel = "Username",
    passwordLabel = "Password",
    bindAllTitle = "Listen on all interfaces (0.0.0.0)",
    bindAllSub = "Recommended so hotspot, Wi-Fi and USB work simultaneously",
    sectionSystem = "System & Appearance",
    keepAwakeTitle = "Keep CPU awake while running",
    keepAwakeSub = "Prevents disconnects when the screen turns off",
    languageTitle = "Language",
    themeTitle = "Theme",
    themeDark = "Dark",
    themeLight = "Light",
    themeSystem = "System",
    restartRequiredHint = "Changes to ports or credentials apply after restarting the proxy.",
    applyAndRestart = "Apply & Restart",
    save = "Save",
    cancel = "Cancel",
    needAtLeastOneProxy = "Enable at least one server (HTTP or SOCKS5).",
    startFailedPrefix = "Failed to start server: ",
    aboutCardTitle = "Built-in browser help page",
    aboutCardBody = "If another device opens the HTTP proxy IP:Port directly in its browser, Bridge Proxy serves a quick status & PAC setup page automatically.",
    notificationSubtextFmt = { ip, port, clients -> "$ip:$port  •  $clients clients" },
    stopActionLabel = "Stop",
    testProxy = "Test Proxy Connection",
    testingProxy = "Testing…",
    wifiIsolationNote = "If the second device connects on shared Wi-Fi without data flow, check if AP/Client Isolation is enabled on your router.",
    tapInterfaceHint = "Tap any interface to select its IP manually:",
    bindWarningSingleIp = "Listen on all interfaces (0.0.0.0) is disabled; enable it in Settings so hotspot and Wi-Fi both work."
)

fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}

fun formatSpeed(bytesPerSec: Long): String = "${formatBytes(bytesPerSec)}/s"

fun formatUptime(elapsedMs: Long): String {
    val totalSec = (elapsedMs / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) {
        String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}
