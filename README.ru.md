# Underlay

[![Maven Central](https://img.shields.io/maven-central/v/com.timkrest/underlay?label=Maven%20Central)](https://central.sonatype.com/artifact/com.timkrest/underlay)
[![CI](https://github.com/timkrest/Underlay/actions/workflows/ci.yml/badge.svg)](https://github.com/timkrest/Underlay/actions/workflows/ci.yml)

[English version](README.md)

Размытая подложка для диалогов и оверлеев, которые живут **в своём окне**, начиная с API 23.

<img src="docs/demo.gif" width="300" alt="Sample на Galaxy S25: диалог, popup, нижняя шторка и View-диалог над размытой лентой, затем прозрачная активити и оверлей в том же окне с цветом fallback">

```kotlin
Dialog(
    onDismissRequest = ::dismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .blurredUnderlay(
                blurRadius = 16.dp,
                tint = Color.Black.copy(alpha = 0.3f),
                fallback = MaterialTheme.colorScheme.surface,
            ),
    ) {
        // содержимое диалога
    }
}
```

## Зачем

`Dialog` — отдельное окно, и `Modifier.blur()` внутри него не достаёт до активити под ним ([задача в
трекере](https://issuetracker.google.com/issues/296272625); Compose UI 1.13 добавляет
`blurBehindRadius` — это тот же флаг для API 31+). Underlay размывает окно под ним:
`FLAG_BLUR_BEHIND` на API 31+, размытый снимок в остальных случаях. В отличие от haze, ему не нужно
помеченное Compose-дерево: под оверлеем могут быть View или чужой код, а сам оверлей может быть
View-`Dialog` или `PopupWindow`.

Подробности: [как это устроено](docs/how-it-works.ru.md),
[статья](docs/article-window-boundary.ru.md).

## Установка

```kotlin
dependencies {
    implementation("com.timkrest:underlay:0.8.1")
}
```

`minSdk 23`, байткод Java 11. Compose runtime и UI подключаются как `api`.

## Источники

| Источник | Когда | Что рисуется |
|----------|-------|--------------|
| `SystemBlur` | API 31+, своё окно, межоконное размытие включено | Система размывает всё за окном или под `shape`, сверху тинт |
| `Snapshot` | Есть host-окно, которое можно снять или нарисовать | Host-окно, снятое или нарисованное вживую, уменьшенное ×4 и размытое, под тинтом |
| `Pending` | Снимок готовится или ждёт, пока host-окно появится на экране | Только тинт |
| `Fallback` | Нет своего окна, нет host-окна, снять не удалось или размывать нельзя | Цвет `fallback` |

Неудачный повторный снимок оставляет прежний, пока тот подходит к host-окну. Энергосбережение
выключает межоконное размытие, и открытые оверлеи переходят на `Snapshot`. На Samsung Galaxy и
некоторых других устройствах его нет, там всегда `Snapshot`. Если в специальных возможностях
включена "Reduce blur effects" или в параметрах разработчика выключена "Allow window-level blurs",
все оверлеи рисуют `Fallback`.

При том же `blurRadius` `SystemBlur` выглядит чуть слабее: у системы свой фильтр
([как это устроено](docs/how-it-works.ru.md)).

## Состояние и обновление

```kotlin
val underlay = rememberUnderlayState()

Box(
    modifier = Modifier.blurredUnderlay(
        blurRadius = 16.dp,
        tint = Color.Black.copy(alpha = 0.3f),
        fallback = MaterialTheme.colorScheme.surface,
        state = underlay,
        onSourceChange = { source -> Log.d("underlay", "$source") },
    ),
) {
    Text("${underlay.source}")
    Button(onClick = { underlay.refresh() }) { Text("Обновить") }
}
```

`Snapshot` переснимается, когда host-окно меняет размер, по `refresh()` и в Compose при смене
конфигурации (с View вызывайте `refresh()`). С `liveSnapshot = true` он следует за host-окном. На
API 31+ подложка сама рисует view host-окна на GPU в кадре после каждого кадра host-окна, без
захвата. Ниже API 31 и над host-окном, в котором виден `SurfaceView`, `TextureView` или `WebView`,
снимок вместо этого переснимается на каждом кадре host-окна с отставанием в пару кадров, ценой
захвата и размытия на кадр. `refresh()` держит старый снимок на экране, пока не готов новый, а
`source` равен null, пока состояние не передано ни одному оверлею или его окно не показано; если
оверлеев несколько, он следует за открытым последним.

## Размытие за жестом

```kotlin
val offset = remember { Animatable(0f) }

Modifier.blurredUnderlay(
    blurRadius = 24.dp,
    tint = Color.Black.copy(alpha = 0.3f),
    fallback = MaterialTheme.colorScheme.surface,
    progress = { 1f - offset.value / sheetHeight },
)
```

`progress` от 0 до 1 масштабирует радиус и непрозрачность всего, что рисует подложка, так что
размытие следует за перетаскиванием, predictive back или анимацией появления. Лямбда читается вне
композиции: новое значение перерисовывает подложку и ничего не рекомпозирует. Значения за краями
обрезаются, `NaN` считается нулём. Снимок становится непрозрачным, когда радиус доходит до 8 px:
размытие слабее выдало бы, что он вчетверо меньше. Ниже API 31 каждый радиус считает CPU, и размытие
может отставать от пальца на кадр-другой.

## Форма и зерно

```kotlin
Modifier.blurredUnderlay(
    blurRadius = 16.dp,
    tint = Color.Black.copy(alpha = 0.3f),
    fallback = MaterialTheme.colorScheme.surface,
    shape = RoundedCornerShape(28.dp),
    noise = 0.05f,
)
```

С `shape` подложка покрывает только эту форму при любом источнике: снимок, тинт и `fallback`
обрезаются по ней. Размыть под формой система может только через фон окна, поэтому `SystemBlur`
требует трёх условий: композабл заполняет своё окно, окно прозрачное (`android:windowIsTranslucent`
в его теме), а форма — прямоугольник или скруглённый прямоугольник с четырьмя одинаковыми углами.
Тогда Underlay заменяет фон окна прозрачным скруглённым и возвращает старый, когда отпускает окно.
Любая другая подложка с формой, в том числе в попапе, использует `Snapshot`, так что размытая
область не зависит от источника. Compose-`Dialog` с `DialogProperties` по умолчанию подгоняет окно
под композабл. Его тема — `android:dialogTheme` темы активити, а с `decorFitsSystemWindows = false`
сама тема активити; стандартные темы диалогов непрозрачные.

`noise` рисует неподвижное зерно поверх фона и под тинтом при любом источнике, от 0, без зерна, до
1, только зерно. Значение вне этого диапазона бросает исключение.

## Резкий элемент

```kotlin
val spotlight = rememberUnderlayCutout(shape = CircleShape)

AddButton(Modifier.underlayCutout(spotlight))

Modifier.blurredUnderlay(
    blurRadius = 16.dp,
    tint = Color.Black.copy(alpha = 0.3f),
    fallback = MaterialTheme.colorScheme.surface,
    cutout = spotlight,
)
```

Над элементом host-окна с `Modifier.underlayCutout` подложка ничего не рисует, например для
подсказки или онбординга, и вырез следует за элементом, когда тот движется или прокручивается.
Затемнение, размытие и фон самого окна там видны. Если один вырез стоит на нескольких элементах,
вырезается размещённый последним. Системное размытие не умеет пропускать часть окна, поэтому
подложка с вырезом работает через `Snapshot` или `Fallback`.

## View

```kotlin
class FrostedDialogFragment : DialogFragment(R.layout.frosted_dialog) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        dialog?.window?.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        dialog?.window?.setDimAmount(0f)
        view.blurredUnderlay(
            blurRadius = 16f * resources.displayMetrics.density,
            tint = 0x4D000000,
            fallback = requireContext().getColor(R.color.surface),
        )
    }
}
```

Подложка становится фоном View, радиус в пикселях. У `ViewUnderlay` есть `source`, `refresh()`,
сеттеры и `remove()`, который возвращает старый фон; другой фон тоже снимает подложку.
`cornerRadius` в пикселях и `noise` работают как `shape` и `noise` выше, только вместо композабла
сама View, а `progress` - как `progress`; `setCutout(target, cornerRadius)` вырезает view host-окна,
`setCutout(null)` убирает вырез. Чтобы View-`Dialog` получил `SystemBlur` под `cornerRadius`,
передайте `overlayWindow = dialog.window`; у `PopupWindow` окна нет, там всегда `Snapshot`. Окно, в
котором этой View нет, игнорируется. Вызывайте на главном потоке, на своей View, а не на `decorView`
или шторке `BottomSheetDialog`. Подложка сохраняет outline и padding старого фона, так что
`clipToOutline` скругляет её углы. `onSourceChange` не срабатывает раньше, чем `blurredUnderlay`
вернёт управление, а `source` равен null, пока View не прикреплена к окну.

## Ограничения

- Вешайте модификатор один раз на окно. Без `shape` вешайте его на композабл во всё окно:
  `SystemBlur` размывает всё за окном, `Snapshot` — только композабл. Окно Compose-`Dialog` по
  умолчанию не на весь экран; `DialogProperties` из сниппета выше делают его таким.
- Снимок всегда делается с окна активити, даже под диалогом, открытым поверх другого диалога.
- У прозрачной активити нет host-окна: без `SystemBlur` она рисует `fallback`. Оверлей внутри окна
  активити рисует его всегда; для него нужна библиотека размытия внутри окна.
- `SurfaceView` в host-окне оставляет в снимке дыру: его пиксели на отдельной поверхности.
- Host-окно с `FLAG_SECURE` снимается только в защищённое окно оверлея, иначе вместо `Snapshot`
  будет `Fallback`, пока флаг не снимут. Compose-`Dialog` и `Popup` по умолчанию наследуют этот
  флаг.

## Совместимость

Каждая сборка сверяет публичный API с [`underlay/api/underlay.api`](underlay/api/underlay.api).
Патч-релизы его не ломают; до 1.0.0 минорный релиз может, и changelog об этом пишет. Новый
параметр у функции с `Dp` или `Color` меняет её манглированное JVM-имя и требует пересборки.
Новый `UnderlaySource` может появиться в любом релизе, поэтому `when` по нему нужна ветка `else`.

## Сэмпл

По оверлею на каждый вид окна, с активным источником и слайдером радиуса:

```bash
./gradlew :sample:installDebug
```

## Как поучаствовать

[CONTRIBUTING.md](CONTRIBUTING.md). Самый полезный отчёт — какой источник выбрался на вашем
устройстве. Вклад покрывается [CLA](CLA.md).

## Лицензия

Apache 2.0, см. [LICENSE](LICENSE). Уязвимости — через [SECURITY.md](SECURITY.md).
