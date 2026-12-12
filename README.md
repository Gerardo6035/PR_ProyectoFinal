# PR_ProyectoFinal — EFOOTBALL BITS
Proyecto Final de Programación de Redes

Aplicación cliente-servidor distribuida en Java para un juego de cartas coleccionables de fútbol, con registro e inicio de sesión seguro, catálogo de 111 futbolistas, formación táctica 4-3-3 (11 posiciones con control anti-reroll) y duelos estratégicos por turnos de 11 rondas con pistas parciales. Implementa comunicación concurrente mediante **sockets TCP estándar**, **sockets seguros SSL/TLS (TLSv1.3 / TLSv1.2)**, **UDP Unicast**, **Multicast UDP** y **Base de Datos Relacional en PostgreSQL**.

## Integrantes
- Luis Gerardo Ambrocio Montan
- Jared Cano Martinez

---

## Estructura del Repositorio
- `src/main/java/server/`: Código del servidor concurrente (`PRProyServer.java`) y capa de persistencia JDBC (`ConexionBD.java`).
- `src/main/java/cliente/`: Cliente jugador con interfaz gráfica Swing (`PRProyCliente.java`, `InterfazEfootball.java`) y cliente espectador de consola (`PRProyMonitor.java`).
- `config/`: Archivo de configuración (`pr.properties`), certificado público (`server-cert.cer`) y almacenes SSL/TLS de prueba (`keystore.jks`, `truststore.jks`). *No incluye contraseñas reales de producción ni de base de datos local.*
- `doc/`: Documento técnico final en PDF.
- `scripts/`: Script SQL (`BD/efootball_bits.sql`), catálogo de imágenes (`IMAGENES/EFOOTBALL_BITS_IMG/`) y scripts `.bat` de compilación y arranque para Windows (`compilar.bat`, `iniciar_servidor.bat`, `iniciar_monitor.bat`, `iniciar_cliente.bat`).
- `pom.xml`: Descriptor de dependencias y compilación con Apache Maven.

---

## Arquitectura de Red y Puertos

| Canal | Protocolo | Dirección / Puerto | Uso en la aplicación |
| :--- | :--- | :--- | :--- |
| **Monitor / Espectador** | TCP Estándar (`ServerSocket` / `Socket`) | `5001` | Consultas de `RANKING`, `DUELOS` activos y cierre `SALIR` desde `PRProyMonitor`. |
| **Juego Principal** | TCP Seguro (`SSLServerSocket` / `SSLSocket`, TLS 1.3 / 1.2) | `5002` | `REGISTRO` y `LOGIN` (`pgcrypto`), catálogo, transferencia de imágenes en Base64, Draft 4-3-3 anti-reroll, duelos de 11 rondas y ranking. |
| **Reacciones en vivo** | UDP Unicast (`DatagramSocket`) | `5003` | Registro (`REG_UDP`) y reenvío rápido sin conexión de emojis (`EMOTE`) durante los duelos. |
| **Anuncios Globales** | Multicast UDP (`MulticastSocket`) | `228.5.6.7:5004` | Difusión grupal en tiempo real de inicio y resultado final de cada duelo a todos los clientes y monitores. |
| **Base de Datos** | JDBC sobre TCP | `localhost:5432` | Persistencia transaccional en PostgreSQL (`efootball_bits`) desde `PRProyServer`. |

---

## Requisitos y Dependencias
- **Lenguaje:** Java JDK 22 (compatible con JDK 23)
- **Gestor de dependencias / Construcción:** Apache Maven 3.9+ (o IDE como Apache NetBeans / IntelliJ IDEA)
- **Base de Datos:** PostgreSQL 15+ con extensión `pgcrypto`
- **Dependencias Maven (`pom.xml`):** Driver JDBC de PostgreSQL (`org.postgresql:postgresql`)

---

## 1. Clonación del Repositorio
```bash
git clone [https://github.com/Gerardo6035/PR_ProyectoFinal.git](https://github.com/Gerardo6035/PR_ProyectoFinal.git)
cd PR_ProyectoFinal
```

---

## 2. Configuración de Base de Datos, Red y SSL/TLS

### 2.1 Base de Datos (PostgreSQL)
1. Crear una base de datos vacía llamada `efootball_bits` en PostgreSQL (pgAdmin o `psql`).
2. Ejecutar el script `scripts/BD/efootball_bits.sql` para habilitar `pgcrypto`, crear los tipos `ENUM` y las 4 tablas (`usuarios`, `futbolistas`, `partidas`, `cartas_partida`), e insertar los 111 futbolistas y las cuentas de prueba.

### 2.2 Archivo `config/pr.properties` y variables de entorno
Editar `config/pr.properties` colocando la contraseña local de PostgreSQL en `pr.password=` (se mantiene vacía en el repositorio por seguridad):

```properties
pr.user=postgres
pr.password=TU_CONTRASENA_POSTGRES
pr.url=jdbc:postgresql://localhost:5432/efootball_bits
pr.driver=org.postgresql.Driver
pr.keystore_password=elbatipibeCR7
pr.truststore_password=elbatipibeCR7
```

Opcionalmente, las credenciales y el host del servidor pueden sobrescribirse mediante variables de entorno:
- `DB_URL`, `DB_USER`, `DB_PASSWORD`, `DB_DRIVER`
- `KEYSTORE_PASSWORD` (servidor) y `TRUSTSTORE_PASSWORD` (cliente)
- `SERVER_HOST` (por defecto `127.0.0.1`; usar la IPv4 del servidor para pruebas en red local)

### 2.3 Certificados SSL/TLS de prueba
La carpeta `config/` incluye el certificado y almacenes de prueba (`keystore.jks`, `truststore.jks` y `server-cert.cer`). Si se desea regenerarlos manualmente:

```bash
keytool -genkeypair -alias servercert -keyalg RSA -keysize 2048 -keystore config/keystore.jks -validity 365 -storepass elbatipibeCR7 -keypass elbatipibeCR7
keytool -exportcert -alias servercert -keystore config/keystore.jks -file config/server-cert.cer -storepass elbatipibeCR7
keytool -importcert -alias servercert -file config/server-cert.cer -keystore config/truststore.jks -storepass elbatipibeCR7 -noprompt
```

---

## 3. Compilación

- **En Windows (script incluido):** ejecutar `scripts\compilar.bat`
- **Desde terminal (Windows / macOS / Linux con Maven):**
```bash
mvn clean compile
```

---

## 4. Orden de Arranque

> **Importante:** El servidor debe iniciarse siempre **antes** que el monitor o los clientes jugadores.

### Opción A: Scripts en Windows (`scripts/`)
1. `scripts\iniciar_servidor.bat` (verificar en consola que abrieron los puertos `5001`, `5002`, `5003` y el grupo `228.5.6.7:5004`).
2. `scripts\iniciar_monitor.bat` (cliente espectador de consola).
3. `scripts\iniciar_cliente.bat` (ejecutar dos instancias para disputar un duelo).

### Opción B: Maven o IDE (Windows / macOS / Linux)
1. **Servidor:**
```bash
mvn exec:java -Dexec.mainClass="server.PRProyServer"
```
2. **Cliente Monitor (espectador):**
```bash
mvn exec:java -Dexec.mainClass="cliente.PRProyMonitor"
```
3. **Clientes Jugadores (dos ventanas):**
```bash
mvn exec:java -Dexec.mainClass="cliente.PRProyCliente"
```

## 5. Comandos y Casos de Prueba

### Cuentas de prueba precargadas (`pgcrypto`)
- **Jugador 1:** `gerardo` / `1234`
- **Jugador 2:** `jared` / `1234`
- También se pueden registrar cuentas nuevas desde el botón **Crear cuenta** en la pantalla de Login.

### Comandos del Cliente Monitor (`PRProyMonitor` — TCP `5001`)
- `RANKING`: Muestra el Top 10 de jugadores (victorias, empates y derrotas) desde PostgreSQL.
- `DUELOS`: Lista las partidas activas en curso con marcador y ronda actual (`Ronda X/11`).
- `SALIR`: Cierra la conexión TCP y finaliza el hilo receptor Multicast.

### Casos de prueba principales
1. **Autenticación SSL/TLS:** Iniciar sesión con `gerardo` en la ventana 1 y `jared` en la ventana 2; comprobar en consola el cifrado negociado (`TLS_AES_256_GCM_SHA384`) y el rechazo ante contraseña incorrecta.
2. **Catálogo e imágenes remotas:** Abrir **Futbolistas** y verificar la carga asíncrona de las 111 cartas descargadas en Base64 desde el servidor.
3. **Draft 4-3-3 con anti-reroll:** Completar los 11 espacios en **Draft** (1 `PT`, 4 `CT`, 3 `MC`, 1 `EI`, 1 `DC`, 1 `ED`). Verificar que cerrar el diálogo de 3 cartas sin elegir conserva las mismas 3 opciones al volver a abrir ese espacio.
4. **Emparejamiento y Multicast:** Pulsar **Ir al duelo** → **Buscar Duelo** en ambas ventanas y verificar el anuncio `DUELO INICIADO` en los dos clientes y en `PRProyMonitor`.
5. **Reacciones UDP Unicast:** Pulsar los botones de emojis (`BUENA!`, `UFF!`, `CRACK!`, `MURO DEFENSIVO!`, `BUEN PARTIDO!`) y comprobar su llegada inmediata en `[UDP EN VIVO]`.
6. **Duelo de 11 rondas y persistencia:** Alternar ataques (`ATQ`, `CTR`, `DEF`) y defensas tras leer la pista del rival, verificando la banda `"USADA"` sobre cartas jugadas. Al terminar la ronda 11, confirmar el anuncio `RESULTADO GLOBAL`, la actualización de `RANKING` en `PRProyMonitor` y el reinicio del Draft a `0 / 11` al pulsar **Salir de sala**.
