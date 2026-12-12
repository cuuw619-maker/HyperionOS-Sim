# HyperionOS Sim

Симуляция мобильной ОС на Kotlin: корпус телефона и рабочий стол внутри него.
Почти вся отрисовка идёт через собственный лёгкий движок
(`engine/`, описание — [ENGINE.md](ENGINE.md)). Без Compose, AndroidX и
сторонних библиотек.

## Что уже есть

- **Корпус телефона** — металлическая рамка, кнопки, камера, мягкая тень.
- **Рабочий стол** — обои, две страницы, док, точки страниц.
- **Полоса жестов** работает:
  - свайп вверх от полосы (или тап по ней) — шторка всех приложений;
  - горизонтальный свайп по сетке — смена страницы;
  - свайп от левого/правого края — «назад» из приложения и шторки;
  - свайп вниз по шторке — закрыть.
- **Шторка приложений** — все 24 приложения, открывается с продолжением жеста.
- **Экран приложения** — большая иконка, название, «Назад», системный back.
- **Статус-бар** — часы, сеть, Wi-Fi, настоящий уровень батареи.
- **Ресурсы с телефона** — обои и иконки из `/storage/emulated/0/HyperionOS`;
  если файлов нет, рисуются аккуратные заглушки.

## Сборка

Проект: AGP 8.7.3, Kotlin 2.0.21, minSdk 26, targetSdk 35.

```bash
./gradlew assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease    # app/build/outputs/apk/release/app-release.apk
```

APK можно получить и без компьютера: **Actions → Build APK → Run workflow**
(собираются debug и release, оба лежат в артефактах).

## Ресурсы

```
/storage/emulated/0/HyperionOS/
  wallpaper/<тема>/<картинка>    ← обои (png/webp/jpg)
  App_Icon/<тема>/<slug>.png     ← иконки
  phoneFrame/                    ← задел под картинки рамки
```

Имена иконок: `<slug>.png`, `ic_<slug>.png`, `<slug>_icon.png`.
Slug: `phone`, `messages`, `camera`, `browser`, `gallery`, `settings`,
`clock`, `calculator`, `files`, `music`, `notes`, `weather`, `maps`, `mail`,
`store`, `games`, `calendar`, `recorder`, `compass`, `translate`, `books`,
`health`, `wallet`, `podcasts`.

Тема со словом «hyper» в названии приоритетнее, иначе берётся первая по
алфавиту. Доступ к общей памяти выдаётся карточкой на рабочем столе.

## Код

```
engine/                     собственный UI-движок
  Density Theme Spring Ticker
  Surface IconPainter StatusBar
  Scene SceneHost EdgeBackGesture DeviceFrame

sim/
  MainActivity.kt           полноэкранный режим, доступ к файлам
  data/Apps.kt              приложения, страницы, док
  data/AssetStore.kt        обои и иконки из HyperionOS (LruCache)
  data/SystemStatus.kt      часы и батарея
  scenes/HomeScene.kt       рабочий стол, пейджер, жест шторки
  scenes/AppDrawerScene.kt  шторка приложений
  scenes/AppScene.kt        экран приложения-заглушки
  ui/Backdrop.kt            обои или градиент
```

## Идеи дальше

- экран блокировки и разблокировка свайпом;
- виджеты на второй странице;
- настройки симуляции (тема, размер сетки, обои);
- сохранение позиции страниц.
