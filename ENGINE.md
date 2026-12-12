# Движок HyperionOS

Маленький UI-движок поверх `android.view.View`, без Compose и без AndroidX.
Живёт в `app/src/main/java/com/narezany/hyperion/engine/` и не знает ничего
про мобильную ОС: сцены, анимации, рисование и жесты — его единственная работа.

## Из чего состоит

| Файл | Назначение |
|---|---|
| `Density` | dp/sp → пиксели |
| `Theme` + `Colors` | цвета и прозрачность, тема одна на всё приложение |
| `Spring` + `Ease` | пружинная анимация и кривые |
| `Ticker` | кадры через `Choreographer`, сам останавливается, когда не нужен |
| `Surface` | обёртка над `Canvas`: плашки, текст, картинки, клипы, градиенты |
| `IconPainter` | иконка из PNG или заглушка, с кэшем готовых битмапов |
| `StatusBar` | часы, сеть, Wi-Fi, батарея |
| `Scene` | базовая сцена: `draw`, `update`, `onTouch`, `onBackPressed` |
| `SceneHost` | стек сцен, кадровый цикл, раздача касаний |
| `EdgeBackGesture` | свайп «назад» от края экрана |
| `DeviceFrame` | корпус телефона: картинка из `phoneFrame/` или нарисованный |
| `FrameGeometry` | находит область экрана на картинке корпуса |

## Кадры

`SceneHost` держит `Ticker`. Сцена, которая что-то анимирует, вызывает
`requestFrame()`; `update(dt)` двигает `Spring`-ы. Когда ни одна сцена кадр
не попросила, тикер останавливается — статичный рабочий стол не жжёт батарею.

```kotlin
override fun update(dt: Float) {
    if (panel.update(dt)) requestFrame()
}
```

## Рисование

`Surface` — единственная точка рисования. Он создаётся один раз в `SceneHost`,
`begin(canvas)` вызывается на каждый `onDraw`, сцены получают его в `draw`.

```kotlin
override fun draw(surface: Surface) {
    surface.roundRect(card, 28f, theme.surface)
    surface.textCentered("Назад", card.centerX(), card.centerY(), 16f, theme.onAccent)
    surface.bitmapAt(cachedIcon, left, top)
}
```

Плюс `raw` для `save/translate/saveLayerAlpha`, когда сцене нужен Canvas напрямую.

## Кэш — главное правило движка

В кадре нельзя создавать градиенты, клипы и ходить в файловую систему.
Всё статичное рисуется один раз в битмап и дальше кладётся через `bitmapAt`:

- `Backdrop` — обои, градиент и затемнения (пересобирается при смене размера/обоев);
- `IconPainter` — иконки (ключ: slug + размер);
- `DeviceFrame` — корпус (пересобирается при смене размера или картинки).

Размеры видны сцене в `onSizeChanged`; `Backdrop.invalidate()` сбрасывает
кэш после выдачи доступа или смены файлов.

## Сцены и стек

```kotlin
host.start(HomeScene(onRequestPermission))
host.push(AppDrawerScene(progress))
host.pop()
```

- `push` кладёт сцену сверху, нижние продолжают рисоваться;
- `back()` сначала спрашивает верхнюю сцену (`onBackPressed`), и только потом
  снимает её со стека;
- корневую сцену снять нельзя.

## Корпус

`DeviceFrame` живёт двумя режимами:

1. **картинка** — `setFrameImage(bitmap)`; `FrameGeometry.screenRect()` находит
   на ней тёмную область экрана, туда и кладётся содержимое;
2. **рисованный** — металлическая рамка, боковые кнопки, камера.

В обоих режимах ребёнок (сцена) измеряется ровно под область экрана,
а `dispatchDraw` обрезает его по скруглению.

## Жесты

- `EdgeBackGesture` — общий для шторки и экрана приложения: сцена решает,
  закрыть или отменить, по `progress` и `wasReleased`.
- Свайпы страниц и шторки считаются в сценах через `VelocityTracker` и
  `Spring.snap()`: палец двигает значение, отпускание — `Spring.to()`.
- Все пороги в dp, никаких магических пикселей.
- Root для жестов не нужен: это обычные `MotionEvent` внутри `View`.

## Кадр жизни сцены

```
attach → onAttach → onSizeChanged → [draw / update / touch] → onDetach
```

`onAttach` — загрузить ресурсы и создать виджеты движка;
`onSizeChanged` — посчитать раскладку (прямоугольники иконок и кнопок);
`onDetach` — освободить всё, что держало контекст.
