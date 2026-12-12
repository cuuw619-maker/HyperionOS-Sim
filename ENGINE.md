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
| `IconPainter` | иконка из PNG или цветная заглушка с буквой |
| `StatusBar` | часы, сеть, Wi-Fi, батарея |
| `Scene` | базовая сцена: `draw`, `update`, `onTouch`, `onBackPressed` |
| `SceneHost` | стек сцен, кадровый цикл, раздача касаний |
| `EdgeBackGesture` | свайп «назад» от края экрана |
| `DeviceFrame` | корпус телефона, обрезает содержимое по экрану |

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
    surface.clipRound(iconRect, 22f) { /* ... */ }
}
```

Плюс: `raw` для `save/translate/saveLayerAlpha`, когда сцене нужен Canvas напрямую.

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

## Жесты

- `EdgeBackGesture` — общий для шторки и экрана приложения: сцена решает,
  закрыть или отменить, по `progress` и `wasReleased`.
- Свайпы страниц и шторки считаются в сценах через `VelocityTracker` и
  `Spring.snap()`: палец двигает значение, отпускание — `Spring.to()`.
- Все пороги в dp, никаких магических пикселей.

## Кадр жизни сцены

```
attach → onAttach → onSizeChanged → [draw / update / touch] → onDetach
```

`onAttach` — загрузить ресурсы и создать виджеты движка;
`onSizeChanged` — посчитать раскладку (прямоугольники иконок и кнопок);
`onDetach` — освободить всё, что держало контекст.
