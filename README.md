# 🎬 VideoImageConverter

**Десктопный конвертер изображений и видео на Kotlin Multiplatform / Compose Desktop**

![Version](https://img.shields.io/badge/version-1.5.1-blue)
![Kotlin](https://img.shields.io/badge/Kotlin-Multiplatform-purple)
![Compose](https://img.shields.io/badge/Compose-Desktop-green)

## 🎨 Демонстрация

<img src="videoImageConverter.gif" width="400" alt="Превью" />

## 📋 Описание

VideoImageConverter - кроссплатформенное десктопное приложение для конвертации изображений и видеофайлов между популярными форматами. Построено на Kotlin Multiplatform и Compose Desktop 

## ✨ Возможности

### 🖼️ Конвертация изображений
- **Поддерживаемые форматы:** PNG, JPG, WEBP
- Drag & Drop для загрузки файлов
- Пакетная обработка нескольких файлов (с ограничением параллелизма)
- Превью изображений прямо в области загрузки
- Корректная обработка прозрачности при сохранении в JPEG

### 🎥 Конвертация видео
- **Поддерживаемые форматы:** MP4, AVI, MOV, GIF
- Использование JavaCV + FFmpeg (в сборку попадают только нативные библиотеки текущей ОС)
- Сохранение аудиодорожки, если она есть в исходном файле
- Корректная обработка видео с нечётными размерами кадра

### 🎨 Интерфейс
- Material Design 3, светлая и тёмная темы
- Автоматическое определение темы системы и переключение на лету
- В Flatpak тема определяется через XDG Desktop Portal (`org.freedesktop.portal.Settings`)
- Отображение прогресса и статуса каждого файла (в очереди / конвертация / готово / ошибка)
- Локализация строк через Compose Resources
- Выбранная папка сохранения запоминается между запусками (SQLite + Exposed)

## 🛠️ Технологический стек

- **Язык:** Kotlin 2.5.0
- **UI:** Compose Multiplatform 1.13.0 (Material 3)
- **Обработка видео:** JavaCV 1.5.14 + FFmpeg 8.1.2-1.5.14
- **Обработка изображений:** Java ImageIO + `webp-imageio` 0.1.6
- **База данных:** SQLite (`sqlite-jdbc` 3.55.0.0) + Exposed 1.6.2
- **Диалоги файлов:** FileKit 0.17.1 (XDG Portal в Linux/Flatpak)
- **Тема:** platformtools 0.7.5 + XDG Desktop Portal в Linux
- **Сборка:** Gradle 9.8.0

## 🎯 Архитектура

Приложение использует паттерн MVVM:
- **Model:** логика конвертации файлов и хранение настроек
- **ViewModel (`AppViewModel`):** состояние (`StateFlow`) и бизнес-логика
- **View (`App.kt`, `DragAndDrop.kt`):** Compose UI
