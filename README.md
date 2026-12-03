
# Bajamar

**Aplicación Android que vigila el precio de tus productos y suscripciones y te avisa cuando bajan.**

Pegas el enlace de una tienda, la app lee el precio, lo revisa en segundo plano a la frecuencia que elijas y te manda una notificación en cuanto detecta una bajada. Sin cuentas, sin servidor propio y sin enviar tus datos a ninguna parte: todo funciona y se guarda en el propio móvil.

Es un proyecto personal: lo hice porque quería una app que me avisara cuando algo que tengo en el punto de mira baja de precio, sin depender de servicios de terceros ni crear cuentas.

<!-- Sustituye por tus capturas: crea la carpeta docs/screenshots y súbelas ahí -->

<p align="center">
  <img src="docs/screenshots/productos.png" width="220" alt="Lista de productos">
  <img src="docs/screenshots/detalle.png" width="220" alt="Detalle de un producto con varias tiendas">
  <img src="docs/screenshots/bajadas.png" width="220" alt="Historial de bajadas">
</p>

---

## Funcionalidades

- **Seguimiento por enlace**: añade la URL de un producto y la app extrae el precio automáticamente.
- **Varias tiendas por producto**: agrupa enlaces del mismo artículo y compara cuál tiene el mejor precio.
- **Planes y variantes**: para suscripciones o fichas con varias opciones (por ejemplo, *Individual* o *Familiar*) puedes indicar qué plan seguir.
- **Revisión automática en segundo plano**: entre 15 minutos y 7 días, configurable. Se reprograma sola tras reiniciar el móvil.
- **Notificaciones de bajadas**: aviso con el precio anterior y el nuevo, y acceso directo al producto.
- **Historial de bajadas**: registro de todas las bajadas detectadas.
- **Compartir desde el navegador**: con la opción *Compartir* de Android puedes enviar un enlace directamente a Bajamar.
- **Monedas y periodos de cobro**: cada tienda conserva su moneda y su unidad (por ejemplo, `€ / mes`).
- **Tema claro y oscuro**.
- **Estado de cada enlace**: la app te dice si una tienda bloquea la consulta, ya no encuentra la ficha o no ha podido leer el precio.

## Cómo funciona

1. **Descarga la página** con `HttpURLConnection` (con límite de tamaño, tiempos de espera y control de redirecciones).
2. **Extrae el precio** analizando el HTML con [jsoup](https://jsoup.org/), a partir de datos estructurados: JSON-LD (`schema.org`), etiquetas Open Graph y `product:*`.
3. **Plan B con WebView**: si el precio no aparece en el HTML porque lo construye JavaScript, la app renderiza la página en un `WebView` restringido (solo HTTPS y solo el mismo dominio) y vuelve a intentarlo.
4. **Steam** se consulta directamente mediante su API pública de tienda, por región.
5. **Compara** el precio nuevo con el último guardado. Si es menor, registra la bajada en SQLite y lanza la notificación.
6. **Programa** las revisiones periódicas con `JobScheduler`, de forma persistente.

## Tecnologías

|                |                                                                        |
| -------------- | ---------------------------------------------------------------------- |
| Lenguaje       | Java 8                                                                 |
| Plataforma     | Android (minSdk 26 · targetSdk 35)                                    |
| Interfaz       | Vistas construidas por código, sin XML de layouts ni librerías de UI |
| Almacenamiento | SQLite (`SQLiteOpenHelper`) y `SharedPreferences`                  |
| Segundo plano  | `JobScheduler` / `JobService`                                      |
| Parseo HTML    | jsoup 1.18.3                                                           |
| Build          | Gradle · Android Gradle Plugin 8.7.3                                  |
| Tipografía    | DM Sans                                                                |

## Estructura del proyecto

```
Bajamar/
├── app/
│   ├── libs/                       # jsoup
│   └── src/main/
│       ├── java/es/ladera/preciovigia/
│       │   ├── MainActivity.java   # Pantallas y navegación
│       │   ├── Skin.java           # Tema, colores y componentes visuales
│       │   ├── Data.java           # Base de datos SQLite
│       │   ├── Tracker.java        # Cola de revisiones, ajustes y notificaciones
│       │   ├── PriceJob.java       # Servicio de revisión periódica
│       │   ├── ShopClient.java     # Descarga de páginas, Steam y WebView
│       │   └── Prices.java         # Extracción y comparación de precios
│       ├── assets/                 # Fuente y licencias de terceros
│       └── res/                    # Iconos, colores y estilos (claro/oscuro)
├── gradle/
├── build.gradle
├── settings.gradle
└── gradlew / gradlew.bat
```

## Compilar y ejecutar

### Requisitos

- [Android Studio](https://developer.android.com/studio) (versión reciente) o JDK 17 y el SDK de Android
- Android SDK 35
- Un dispositivo o emulador con Android 8.0 (API 26) o superior

### Con Android Studio

1. Clona el repositorio:
   ```bash
   git clone https://github.com/cddrdev/bajamar.git
   ```
2. Abre la carpeta en Android Studio y espera a que termine la sincronización de Gradle.
3. Pulsa **Run** con un dispositivo o emulador seleccionado.

### Desde la terminal

```bash
./gradlew assembleDebug
```

El APK se genera en `app/build/outputs/apk/debug/app-debug.apk`. En Windows usa `gradlew.bat` en lugar de `./gradlew`.

## Permisos

| Permiso                                 | Para qué se usa                                |
| --------------------------------------- | ----------------------------------------------- |
| `INTERNET` y `ACCESS_NETWORK_STATE` | Consultar las tiendas                           |
| `RECEIVE_BOOT_COMPLETED`              | Retomar las revisiones tras reiniciar el móvil |
| `POST_NOTIFICATIONS`                  | Avisar de las bajadas (Android 13+)             |

## Privacidad

Bajamar no tiene servidor, cuentas ni analíticas. Los productos y el historial se guardan solo en la base de datos local del dispositivo, y las copias de seguridad de Android están desactivadas. Las únicas conexiones que hace la app son las consultas a las tiendas que tú añades.

## Limitaciones conocidas

- La lectura depende de cómo publique cada tienda sus datos. Si una web no ofrece el precio de forma estructurada ni lo muestra de forma accesible, no se podrá leer.
- Algunas tiendas limitan o bloquean las consultas automáticas. En ese caso la app lo indica y vuelve a intentarlo en la siguiente revisión.
- Android puede retrasar las revisiones en segundo plano para ahorrar batería, así que el intervalo configurado es orientativo.
- Es un proyecto personal pensado para uso individual, no para consultas masivas. Respeta siempre los términos de uso de las tiendas.

## Licencias de terceros

- [jsoup](https://jsoup.org/): licencia MIT (`app/src/main/assets/JSOUP-LICENSE.txt`)
- [DM Sans](https://github.com/googlefonts/dm-fonts): SIL Open Font License 1.1 (`app/src/main/assets/FONT-LICENSE.txt`)

## Licencia

Distribuido bajo licencia MIT. Consulta el archivo [`LICENSE`](LICENSE) para más información.

## Autor

**Carlos de Diego** · [LinkedIn](https://www.linkedin.com/in/carlos-de-diego-70406527b) · [GitHub](https://github.com/cddrdev)
