package com.nexor.vpn

/**
 * Profiles tune node selection; they do not represent separate physical servers.
 */
enum class ModeProfile(
    val title: String,
    val description: String,
    val latencyWeight: Double,
    val stabilityWeight: Double,
    val speedWeight: Double
) {
    UNIVERSAL("Universal", "Сбалансированный режим для повседневных задач.", 0.30, 0.40, 0.30),
    AI("AI", "Стабильные запросы и обмен данными с AI-сервисами.", 0.40, 0.40, 0.20),
    SOCIAL("Social", "Сообщения, ленты и обычное общение.", 0.35, 0.45, 0.20),
    VIDEO("Video", "Пропускная способность и ровная передача видео.", 0.15, 0.35, 0.50),
    GAMING("Gaming", "Низкая задержка и минимальные потери пакетов.", 0.60, 0.30, 0.10),
    WEB("Web", "Быстрый отклик при обычном просмотре сайтов.", 0.40, 0.40, 0.20),
    DOWNLOAD("Download", "Устойчивая пропускная способность.", 0.10, 0.30, 0.60),
    CALLS("Calls", "Задержка, jitter и потери пакетов для звонков.", 0.45, 0.50, 0.05),
    SMART("Smart", "Профиль для будущих правил выбора приложений.", 0.30, 0.40, 0.30)
}
