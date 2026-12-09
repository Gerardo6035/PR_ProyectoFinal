# PR_ProyectoFinal — EFOOTBALL BITS
Proyecto Final de Programación de Redes

Aplicación cliente-servidor distribuida en Java para un juego de cartas coleccionables de fútbol, con formación táctica 4-3-3 (11 posiciones), duelos por turnos con pistas. Implementa comunicación concurrente mediante **sockets TCP estándar**, **sockets seguros SSL/TLS**, **UDP Unicast**, **Multicast UDP** y **Base de Datos Relacional en PostgreSQL**.

## Integrantes
- Luis Gerardo Ambrocio Montan
- Jared Cano Martinez

---

## Estructura del Repositorio
- `src/main/java/server/`: Código del servidor concurrente (`PRProyServer.java`) y capa de persistencia JDBC (`ConexionBD.java`).
- `src/main/java/cliente/`: Cliente jugador con interfaz gráfica Swing (`PRProyCliente.java`, `InterfazEfootball.java`) y cliente espectador de consola (`PRProyMonitor.java`).
- `config/`: Archivo de configuración (`pr.properties`), certificado público (`server-cert.cer`) y almacenes SSL/TLS de prueba (`keystore.jks`, `truststore.jks`). *No incluye contraseñas reales de producción.*
- `doc/`: Documento técnico final en PDF, diagramas de arquitectura/BD/secuencia y evidencias de pruebas.
- `scripts/`: Script SQL (`BD/efootball_bits.sql`), catálogo de imágenes (`IMAGENES/EFOOTBALL_BITS_IMG/`) y scripts `.bat` de arranque.
- `pom.xml`: Descriptor de dependencias y compilación con Maven.

---

## Arquitectura de Red y Puertos

| Canal | Protocolo | Dirección / Puerto | Uso en la aplicación |
| :--- | :--- | :--- | :--- |
| **Monitor / Espectador** | TCP Estándar (`ServerSocket` / `Socket`) | `5001` | Consultas de `RANKING` y `DUELOS` activos desde `PRProyMonitor`. |
| **Juego Principal** | TCP Seguro (`SSLServerSocket` / `SSLSocket`) | `5002` | Login (`pgcrypto`), catálogo, transferencia de imágenes en Base64, Draft 4-3-3 y duelos por turnos. |
| **Reacciones en vivo** | UDP Unicast (`DatagramSocket`) | `5003` | Envío y reenvío rápido sin conexión de emojis/reacciones durante los duelos. |
| **Anuncios Globales** | Multicast UDP (`MulticastSocket`) | `228.5.6.7:5004` | Difusión grupal en tiempo real de inicio y resultado final de duelos a todos los clientes y monitores. |

---

## Requisitos y Dependencias
- **Lenguaje:** Java JDK 22
- **Gestor de dependencias / Construcción:** Apache Maven 3.9+ (o Apache NetBeans 17+)
- **Base de Datos:** PostgreSQL 15+ con extensión `pgcrypto`
- **Dependencias Maven (`pom.xml`):** Driver JDBC de PostgreSQL (`org.postgresql:postgresql`)

---

## 1. Clonación del Repositorio
```bash
git clone [https://github.com/Gerardo6035/PR_ProyectoFinal.git](https://github.com/Gerardo6035/PR_ProyectoFinal.git)
cd PR_ProyectoFinal
