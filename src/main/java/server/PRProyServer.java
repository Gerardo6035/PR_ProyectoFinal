package server;

import java.io.*;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.InvalidPathException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLServerSocketFactory;
import javax.net.ssl.SSLSocket;

public class PRProyServer
{
    //Puertos de transporte
    private static final int PUERTO_TCP = 5001;//TCP estandar (Monitor/Espectador)
    private static final int PUERTO_SSL = 5002;//TCP seguro SSL/TLS (Jugadores)
    private static final int PUERTO_UDP = 5003;//UDP Unicast (Emojis en partida)

    //Multicast
    private static final String IP_GRUPO = "228.5.6.7";
    private static final int PUERTO_MULTICAST = 5004;
    private static final int BUFFER_SIZE = 1024;

    //Bandera compartida para control limpio de hilos
    private static volatile boolean servidorActivo = true;

    //Pool de hilos para atender clientes concurrentes
    private static final ExecutorService poolHilos = Executors.newFixedThreadPool(10);

    //Diccionario de emojis validos para UDP Unicast
    private static final Map<String, String> LIBRO_EMOJIS = new HashMap<>();
    static
    {
        LIBRO_EMOJIS.put("BUENA!", "[BUENA!] Que Cartaza!");
        LIBRO_EMOJIS.put("UFF!", "[UFF!] Imparable!");
        LIBRO_EMOJIS.put("CRACK!", "[CRACK!] Jugador de otro nivel!");
        LIBRO_EMOJIS.put("MURO DEFENSIVO!", "[MURO!] No pasas por aqui!");
        LIBRO_EMOJIS.put("BUEN PARTIDO!", "[GG!] Gran partido Pibe!");
    }

    //Direcciones UDP de clientes conectados para reenviar emojis
    private static final Map<String, InetSocketAddress> clientesUdp = new ConcurrentHashMap<>();

    //Control de sala de espera y duelos activos
    private static final Object LOCK_DUELO = new Object();
    private static int esperandoId = -1;
    private static String esperandoUser = null;
    private static final Map<Integer, DueloActivo> duelosPorUsuario = new ConcurrentHashMap<>();
    private static final Map<Integer, Map<Integer, Integer>> borradoresPorUsuario = new ConcurrentHashMap<>();
    private static final Map<Integer, Map<Integer, OpcionesDraft>> opcionesDraftPorUsuario = new ConcurrentHashMap<>();
    private static final Path RAIZ_IMAGENES = Path.of("scripts", "IMAGENES", "EFOOTBALL_BITS_IMG").toAbsolutePath().normalize();

    private static class OpcionesDraft
    {
        final String respuesta;
        final Set<Integer> ids;

        OpcionesDraft(String respuesta, Set<Integer> ids)
        {
            this.respuesta = respuesta;
            this.ids = ids;
        }
    }

    private static Properties cargarPropiedades()
    {
        Properties propiedades = new Properties();
        Path archivo = Path.of("config", "pr.properties");
        try (InputStream entrada = Files.newInputStream(archivo))
        {
            propiedades.load(entrada);
        } catch (IOException e)
        {
            System.err.println("Error al cargar config/pr.properties: " + e.getMessage());
            throw new IllegalStateException("No se pudo cargar config/pr.properties", e);
        }
        return propiedades;
    }

    public static void main(String[] args)
    {
        //Configuracion de la llave(Keystore)
        String contrasenaKeystore = cargarPropiedades().getProperty("pr.keystore_password");

        System.setProperty("javax.net.ssl.keyStore", "config/keystore.jks");
        System.setProperty("javax.net.ssl.keyStorePassword", contrasenaKeystore.trim());

        System.out.println("INICIANDO SERVIDOR EFOOTBALL BITS (SSL/TLS + TCP + UDP + MULTICAST)...");

        //Hilo 1: Canal UDP Unicast(Emojis en partida)
        Thread hiloEmojisUDP = new Thread(() ->
        {
            try (DatagramSocket socketEmojis = new DatagramSocket(PUERTO_UDP))
            {
                socketEmojis.setSoTimeout(1000);
                byte[] bufferEntrada = new byte[BUFFER_SIZE];
                DatagramPacket paqueteEntrada = new DatagramPacket(bufferEntrada, bufferEntrada.length);

                System.out.println("Canal UDP Unicast (emojis) abierto en el puerto: " + PUERTO_UDP);

                while (servidorActivo)
                {
                    try
                    {
                        socketEmojis.receive(paqueteEntrada);

                        String mensajeUdp = new String(
                                paqueteEntrada.getData(),
                                paqueteEntrada.getOffset(),
                                paqueteEntrada.getLength(),
                                StandardCharsets.UTF_8
                        ).trim();

                        InetAddress ipJugador = paqueteEntrada.getAddress();
                        int puertoJugador = paqueteEntrada.getPort();

                        //Reiniciar longitud del datagrama antes de la siguiente vuelta
                        paqueteEntrada.setLength(bufferEntrada.length);

                        //Despachar procesamiento al pool de hilos con los datos ya extraidos
                        poolHilos.execute(() -> procesarDatagramaUDP(socketEmojis, mensajeUdp, ipJugador, puertoJugador));
                    } catch (SocketTimeoutException ste)
                    {
                        //Ignora el timeout para reevaluar servidorActivo
                    }
                }
            } catch (IOException ioe)
            {
                System.err.println("Error en canal UDP Unicast: " + ioe.getMessage());
            }
        });
        hiloEmojisUDP.start();

        //Hilo 2: Servidor TCP estandar para el segundo tipo de cliente(Monitor)
        Thread hiloMonitorTCP = new Thread(() ->
        {
            try (ServerSocket serverSocket = new ServerSocket(PUERTO_TCP))
            {
                System.out.println("Servidor TCP estandar (Monitor) escuchando en el puerto: " + PUERTO_TCP);

                while (servidorActivo)
                {
                    Socket socketMonitor = serverSocket.accept();
                    String ipMonitor = socketMonitor.getInetAddress().getHostAddress();
                    int puertoMonitor = socketMonitor.getPort();

                    System.out.println("Nueva conexion Monitor TCP -> IP: " + ipMonitor + " Puerto: " + puertoMonitor);
                    poolHilos.execute(new ManejadorMonitor(socketMonitor));
                }
            } catch (IOException ioe)
            {
                if (servidorActivo)
                {
                    System.err.println("Error en servidor TCP Monitor: " + ioe.getMessage());
                }
            }
        });
        hiloMonitorTCP.start();

        //Hilo Principal: Servidor seguro SSL/TLS para los clientes jugadores
        try
        {
            SSLServerSocketFactory ssf = (SSLServerSocketFactory) SSLServerSocketFactory.getDefault();
            try (SSLServerSocket servidorSSL = (SSLServerSocket) ssf.createServerSocket(PUERTO_SSL))
            {
                System.out.println("Servidor seguro SSL/TLS escuchando en el puerto: " + PUERTO_SSL);
                System.out.println("Canal Multicast configurado en " + IP_GRUPO + ":" + PUERTO_MULTICAST);

                while (servidorActivo)
                {
                    SSLSocket socketCliente = (SSLSocket) servidorSSL.accept();
                    String ipCliente = socketCliente.getInetAddress().getHostAddress();
                    int puertoCliente = socketCliente.getPort();

                    System.out.println("Nueva conexion SSL/TLS -> IP: " + ipCliente + " Puerto: " + puertoCliente);
                    poolHilos.execute(new ManejadorCliente(socketCliente));
                }
            }
        } catch (SSLException ssle)
        {
            System.err.println("Error SSL/TLS al iniciar servidor: " + ssle.getMessage());
        } catch (IOException ioe)
        {
            System.err.println("Error al iniciar SSLServerSocket: " + ioe.getMessage());
        } finally
        {
            servidorActivo = false;
            poolHilos.shutdown();
            System.out.println("Servidor apagado completamente.");
        }
    }

    //Procesa registro y reenvio de emojis por UDP Unicast
    private static void procesarDatagramaUDP(DatagramSocket socketEmojis, String mensajeUdp,
                                             InetAddress ipJugador, int puertoJugador)
    {
        String[] partes = mensajeUdp.split("\\|", -1);
        if (partes.length >= 2 && "REG_UDP".equalsIgnoreCase(partes[0]))
        {
            String user = partes[1].trim();
            clientesUdp.put(user, new InetSocketAddress(ipJugador, puertoJugador));
            System.out.println("[UDP] Jugador registrado: " + user + " desde " + ipJugador + ":" + puertoJugador);
        } else if (partes.length >= 3 && "EMOTE".equalsIgnoreCase(partes[0]))
        {
            String emisor = partes[1].trim();
            String codigo = partes[2].trim().toUpperCase();
            String textoFinal = LIBRO_EMOJIS.getOrDefault(codigo, partes[2].trim());
            String reenvio = "EMOTE|" + emisor + "|" + textoFinal;

            System.out.println("[UDP] Emoji recibido de " + emisor + ": " + textoFinal);

            byte[] bufferSalida = reenvio.getBytes(StandardCharsets.UTF_8);
            for (InetSocketAddress destino : clientesUdp.values())
            {
                try
                {
                    DatagramPacket paqueteSalida = new DatagramPacket(
                            bufferSalida,
                            bufferSalida.length,
                            destino.getAddress(),
                            destino.getPort()
                    );
                    socketEmojis.send(paqueteSalida);
                } catch (IOException e)
                {
                    System.err.println("Error al reenviar emoji UDP: " + e.getMessage());
                }
            }
        }
    }

    //Emisor Multicast para anuncios globales(fichajes epicos y duelos)
    private static void enviarAnuncioMulticast(String anuncio)
    {
        try (DatagramSocket socketMulticast = new DatagramSocket())
        {
            InetAddress grupo = InetAddress.getByName(IP_GRUPO);
            byte[] buffer = anuncio.getBytes(StandardCharsets.UTF_8);

            DatagramPacket paquete = new DatagramPacket(
                    buffer,
                    buffer.length,
                    grupo,
                    PUERTO_MULTICAST
            );

            socketMulticast.send(paquete);
            System.out.println("[MULTICAST] Anuncio enviado: " + anuncio);
        } catch (IOException ex)
        {
            System.err.println("Error al enviar anuncio: " + ex.getMessage());
        }
    }

    //Manejador de cliente jugador(SSL/TLS)
    static class ManejadorCliente implements Runnable
    {
        private final SSLSocket socket;
        private int idUsuario = -1;
        private String username = null;

        public ManejadorCliente(SSLSocket socket)
        {
            this.socket = socket;
        }

        @Override
        public void run()
        {
            try (
                    SSLSocket cliente = this.socket;
                    BufferedReader entrada = new BufferedReader(new InputStreamReader(cliente.getInputStream(), StandardCharsets.UTF_8));
                    PrintWriter salida = new PrintWriter(cliente.getOutputStream(), true, StandardCharsets.UTF_8)
            )
            {
                cliente.startHandshake();
                System.out.println("Handshake TLS exitoso. Conexion con: " + cliente.getRemoteSocketAddress());
                System.out.println("Cipher Suite: " + cliente.getSession().getCipherSuite());

                //Mensaje de bienvenida inicial
                salida.println("BIENVENIDO A EFOOTBALL BITS");

                String lineaRecibida;
                while ((lineaRecibida = entrada.readLine()) != null)
                {
                    String respuesta = procesarComandos(lineaRecibida);
                    salida.println(respuesta);

                    if ("SALIR".equalsIgnoreCase(lineaRecibida.trim()))
                    {
                        System.out.println("Cliente desconectado: " + cliente.getInetAddress().getHostAddress());
                        break;
                    }
                }
            } catch (SSLException ssle)
            {
                System.err.println("Error SSL durante la sesion (" + username + "): " + ssle.getMessage());
            } catch (IOException ioe)
            {
                System.err.println("Error en la comunicacion con el cliente (" + username + "): " + ioe.getMessage());
            } finally
            {
                if (username != null)
                {
                    clientesUdp.remove(username);
                }
                if (idUsuario != -1)
                {
                    salirDeDuelo(idUsuario);
                }
            }
        }

        private String procesarComandos(String peticion)
        {
            if (peticion == null || peticion.trim().isEmpty())
            {
                return "ERROR|Peticion vacia";
            }

            String[] partes = peticion.trim().split("\\|", -1);
            String comando = partes[0].trim().toUpperCase();

            if ("SALIR".equals(comando))
            {
                return "Sesion segura finalizada por el servidor";
            }

            if ("LOGIN".equals(comando))
            {
                if (partes.length != 3)
                {
                    return "ERROR|Usa LOGIN|usuario|contrasena";
                }
                String user = partes[1].trim();
                String pass = partes[2].trim();
                String resp = ConexionBD.validarLogin(user, pass);
                if (resp.startsWith("OK|"))
                {
                    this.idUsuario = Integer.parseInt(resp.split("\\|")[1]);
                    this.username = user;
                    System.out.println("Usuario autenticado: " + username + " (ID " + idUsuario + ")");
                }
                return resp;
            }

            if ("REGISTRO".equals(comando))
            {
                if (partes.length != 3)
                {
                    return "ERROR|Usa REGISTRO|usuario|contrasena";
                }
                return ConexionBD.registrarUsuario(partes[1].trim(), partes[2].trim());
            }

            if (this.idUsuario == -1)
            {
                return "ERROR|Inicia sesion primero con LOGIN|usuario|contrasena";
            }

            switch (comando)
            {
                case "PERFIL":
                    return ConexionBD.consultarPerfil(idUsuario);

                case "DRAFT":
                    if (partes.length != 3)
                    {
                        return "ERROR|Usa DRAFT|posicion|orden";
                    }
                    try
                    {
                        String posicion = partes[1].trim().toUpperCase();
                        int orden = Integer.parseInt(partes[2].trim());
                        String posicionEsperada = posicionDelEspacio(orden);
                        if (posicionEsperada == null || !posicionEsperada.equalsIgnoreCase(posicion))
                        {
                            return "ERROR|La posicion no corresponde a ese espacio";
                        }

                        Map<Integer, Integer> borrador = obtenerBorradorCopia(idUsuario);
                        if (borrador.containsKey(orden))
                        {
                            return "ERROR|Ese espacio ya fue elegido y no se puede cambiar";
                        }
                        Set<Integer> idsExcluidos = new HashSet<>(borrador.values());
                        String opcionesPrevias = obtenerOpcionesDraftVigentes(idUsuario, orden, idsExcluidos);
                        if (opcionesPrevias != null)
                        {
                            return opcionesPrevias;
                        }
                        String resultadoDraft = ConexionBD.sortearDraft(posicion, idsExcluidos);
                        registrarOpcionesDraft(idUsuario, orden, resultadoDraft);
                        return resultadoDraft;
                    } catch (NumberFormatException nfe)
                    {
                        return "ERROR|El orden del espacio no es valido";
                    }

                case "FORMACION":
                    if (partes.length != 3)
                    {
                        return "ERROR|Usa FORMACION|orden|id_futbolista";
                    }
                    try
                    {
                        int orden = Integer.parseInt(partes[1].trim());
                        int idFut = Integer.parseInt(partes[2].trim());
                        return seleccionarCartaDraft(idUsuario, orden, idFut);
                    } catch (NumberFormatException nfe)
                    {
                        return "ERROR|Orden o ID de futbolista invalido";
                    }

                case "BORRADOR":
                    return ConexionBD.consultarFormacion(obtenerBorradorCopia(idUsuario));

                case "EQUIPO_DUELO":
                    return ConexionBD.consultarFormacion(obtenerBorradorCopia(idUsuario));

                case "JUGADORES":
                    return ConexionBD.consultarFutbolistas();

                case "IMAGEN":
                    if (partes.length != 2)
                    {
                        return "ERROR|Usa IMAGEN|ruta_relativa";
                    }
                    return responderImagen(partes[1]);

                case "RANKING":
                    return ConexionBD.consultarRanking();

                case "BUSCAR_DUELO":
                    return buscarDuelo(idUsuario, username);

                case "CANCELAR_DUELO":
                    return cancelarDuelo(idUsuario);

                case "ESTADO_DUELO":
                    return consultarEstadoDuelo(idUsuario);

                case "ATACAR":
                    if (partes.length != 3)
                    {
                        return "ERROR|Usa ATACAR|id_carta|atributo";
                    }
                    return procesarAtaque(idUsuario, partes[1], partes[2]);

                case "DEFENDER":
                    if (partes.length != 2)
                    {
                        return "ERROR|Usa DEFENDER|id_carta";
                    }
                    return procesarDefensa(idUsuario, partes[1]);

                case "SALIR_DUELO":
                    return salirDeDuelo(idUsuario);

                default:
                    return "ERROR|Comando no reconocido: " + comando;
            }
        }
    }

    //Manejador de cliente monitor(TCP ESTANDAR)segundo tipo de cliente
    static class ManejadorMonitor implements Runnable
    {
        private final Socket socket;

        public ManejadorMonitor(Socket socket)
        {
            this.socket = socket;
        }

        @Override
        public void run()
        {
            try (
                    Socket monitor = this.socket;
                    BufferedReader entrada = new BufferedReader(new InputStreamReader(monitor.getInputStream(), StandardCharsets.UTF_8));
                    PrintWriter salida = new PrintWriter(monitor.getOutputStream(), true, StandardCharsets.UTF_8)
            )
            {
                salida.println("Bienvenido al Monitor EFOOTBALL BITS. Comandos: RANKING, DUELOS, SALIR");

                String lineaRecibida;
                while ((lineaRecibida = entrada.readLine()) != null)
                {
                    String comando = lineaRecibida.trim().toUpperCase();
                    String respuesta = procesarComandoMonitor(comando);
                    salida.println(respuesta);

                    if ("SALIR".equals(comando))
                    {
                        System.out.println("Monitor desconectado: " + monitor.getInetAddress().getHostAddress());
                        break;
                    }
                }
            } catch (IOException e)
            {
                System.err.println("Error en comunicacion con Monitor TCP: " + e.getMessage());
            }
        }

        private String procesarComandoMonitor(String comando)
        {
            switch (comando)
            {
                case "RANKING":
                    return ConexionBD.consultarRanking();
                case "DUELOS":
                    return consultarDuelosActivos();
                case "SALIR":
                    return "ADIOS, monitor desconectado.";
                default:
                    return "ERROR|Comando no valido. Usa RANKING, DUELOS o SALIR";
            }
        }
    }

    //Logica de duelos por turnos con pistas
    static class DueloActivo
    {
        final int idPartida;
        final int idJ1;
        final String userJ1;
        final int idJ2;
        final String userJ2;
        int ronda = 1;
        final int maxRondas = 11;
        int marcadorJ1 = 0;
        int marcadorJ2 = 0;
        int idAtacanteActual;
        ConexionBD.CartaBD cartaAtaque = null;
        String atributoAtaque = null;
        final Set<Integer> usadasJ1 = new HashSet<>();
        final Set<Integer> usadasJ2 = new HashSet<>();
        String ultimoResultado = "El duelo ha comenzado. Elige tu estrategia.";
        boolean finalizado = false;

        DueloActivo(int idPartida, int idJ1, String userJ1, int idJ2, String userJ2)
        {
            this.idPartida = idPartida;
            this.idJ1 = idJ1;
            this.userJ1 = userJ1;
            this.idJ2 = idJ2;
            this.userJ2 = userJ2;
            this.idAtacanteActual = idJ1;
        }
    }

    private static String consultarDuelosActivos()
    {
        synchronized (LOCK_DUELO)
        {
            Set<DueloActivo> unicos = new HashSet<>(duelosPorUsuario.values());
            StringBuilder sb = new StringBuilder();
            for (DueloActivo d : unicos)
            {
                if (!d.finalizado)
                {
                    if (sb.length() > 0)
                    {
                        sb.append(";");
                    }
                    sb.append(d.userJ1).append(" ").append(d.marcadorJ1)
                            .append(" - ").append(d.marcadorJ2).append(" ").append(d.userJ2)
                            .append(" (Ronda ").append(d.ronda).append("/").append(d.maxRondas).append(")");
                }
            }
            return (sb.length() == 0) ? "OK|No hay duelos activos en este momento" : "OK|" + sb;
        }
    }

    private static Map<Integer, Integer> obtenerBorrador(int idUsuario)
    {
        return borradoresPorUsuario.computeIfAbsent(idUsuario, id -> new ConcurrentHashMap<>());
    }

    private static Map<Integer, Integer> obtenerBorradorCopia(int idUsuario)
    {
        synchronized (LOCK_DUELO)
        {
            return new HashMap<>(obtenerBorrador(idUsuario));
        }
    }

    private static String obtenerOpcionesDraftVigentes(int idUsuario, int orden, Set<Integer> idsExcluidos)
    {
        synchronized (LOCK_DUELO)
        {
            Map<Integer, OpcionesDraft> opcionesUsuario = opcionesDraftPorUsuario.get(idUsuario);
            OpcionesDraft guardadas = (opcionesUsuario != null) ? opcionesUsuario.get(orden) : null;
            if (guardadas == null || guardadas.ids.isEmpty())
            {
                return null;
            }
            for (Integer id : guardadas.ids)
            {
                if (idsExcluidos.contains(id))
                {
                    opcionesUsuario.remove(orden);
                    return null;
                }
            }
            return guardadas.respuesta;
        }
    }

    private static void registrarOpcionesDraft(int idUsuario, int orden, String respuestaDraft)
    {
        if (respuestaDraft == null || !respuestaDraft.startsWith("OK|"))
        {
            return;
        }
        Set<Integer> idsPermitidos = new HashSet<>();
        String contenido = respuestaDraft.substring(3);
        if (!contenido.isEmpty())
        {
            for (String registro : contenido.split(";"))
            {
                int sep = registro.indexOf('~');
                if (sep > 0)
                {
                    try
                    {
                        idsPermitidos.add(Integer.parseInt(registro.substring(0, sep).trim()));
                    } catch (NumberFormatException ignored)
                    {
                    }
                }
            }
        }
        synchronized (LOCK_DUELO)
        {
            opcionesDraftPorUsuario
                    .computeIfAbsent(idUsuario, id -> new ConcurrentHashMap<>())
                    .put(orden, new OpcionesDraft(respuestaDraft, idsPermitidos));
        }
    }

    private static String posicionDelEspacio(int orden)
    {
        if (orden == 1)
        {
            return "PT";
        }
        if (orden >= 2 && orden <= 5)
        {
            return "CT";
        }
        if (orden >= 6 && orden <= 8)
        {
            return "MC";
        }
        if (orden == 9)
        {
            return "EI";
        }
        if (orden == 10)
        {
            return "DC";
        }
        if (orden == 11)
        {
            return "ED";
        }
        return null;
    }

    private static String seleccionarCartaDraft(int idUsuario, int orden, int idFutbolista)
    {
        String posicionEsperada = posicionDelEspacio(orden);
        if (posicionEsperada == null)
        {
            return "ERROR|El espacio debe estar entre 1 y 11";
        }

        ConexionBD.CartaBD carta = ConexionBD.obtenerCarta(idFutbolista);
        if (carta == null)
        {
            return "ERROR|Futbolista no encontrado";
        }
        if (!posicionEsperada.trim().equalsIgnoreCase(carta.posicion.trim()))
        {
            return "ERROR|Ese futbolista no corresponde al espacio " + orden + " (" + posicionEsperada + ")";
        }

        synchronized (LOCK_DUELO)
        {
            DueloActivo duelo = duelosPorUsuario.get(idUsuario);
            if (duelo != null && !duelo.finalizado)
            {
                return "ERROR|No puedes cambiar la alineacion durante un duelo";
            }

            Map<Integer, Integer> borrador = obtenerBorrador(idUsuario);
            Integer cartaExistente = borrador.get(orden);
            if (cartaExistente != null)
            {
                if (cartaExistente == idFutbolista)
                {
                    return "OK|La carta ya estaba asignada a ese espacio";
                }
                return "ERROR|Ese espacio ya fue elegido y no se puede cambiar";
            }
            for (Map.Entry<Integer, Integer> seleccion : borrador.entrySet())
            {
                if (seleccion.getKey() != orden && seleccion.getValue() == idFutbolista)
                {
                    return "ERROR|No puedes repetir un futbolista en tu alineacion";
                }
            }
            Map<Integer, OpcionesDraft> opcionesUsuario = opcionesDraftPorUsuario.get(idUsuario);
            OpcionesDraft permitidas = (opcionesUsuario != null) ? opcionesUsuario.get(orden) : null;
            if (permitidas == null || !permitidas.ids.contains(idFutbolista))
            {
                return "ERROR|Solo puedes elegir una de las 3 cartas sorteadas para este espacio";
            }
            borrador.put(orden, idFutbolista);
            opcionesUsuario.remove(orden);
        }
        return "OK|Carta asignada al espacio " + orden;
    }

    private static boolean borradorCompleto(Map<Integer, Integer> borrador)
    {
        if (borrador == null || borrador.size() != 11)
        {
            return false;
        }
        Set<Integer> unicos = new HashSet<>(borrador.values());
        if (unicos.size() != 11)
        {
            return false;
        }
        for (int orden = 1; orden <= 11; orden++)
        {
            if (!borrador.containsKey(orden))
            {
                return false;
            }
        }
        return true;
    }

    private static String responderImagen(String ruta)
    {
        try
        {
            String rutaLimpia = ruta == null ? "" : ruta.trim();
            Path relativa = Path.of(rutaLimpia);
            if (rutaLimpia.isEmpty() || relativa.isAbsolute())
            {
                return "ERROR|Ruta de imagen invalida";
            }
            Path archivo = RAIZ_IMAGENES.resolve(relativa).normalize();
            if (!archivo.startsWith(RAIZ_IMAGENES) || !Files.isRegularFile(archivo))
            {
                return "ERROR|No se encontro la imagen solicitada";
            }
            if (Files.size(archivo) > 5_000_000)
            {
                return "ERROR|La imagen supera el tamano permitido";
            }
            byte[] datos = Files.readAllBytes(archivo);
            return "OKIMG|" + Base64.getEncoder().encodeToString(datos);
        } catch (IOException | InvalidPathException e)
        {
            return "ERROR|No se pudo leer la imagen";
        }
    }

    private static String salirDeDuelo(int idUsuario)
    {
        synchronized (LOCK_DUELO)
        {
            if (esperandoId == idUsuario)
            {
                esperandoId = -1;
                esperandoUser = null;
            }
            DueloActivo duelo = duelosPorUsuario.get(idUsuario);
            if (duelo != null)
            {
                if (!duelo.finalizado)
                {
                    ConexionBD.eliminarPartida(duelo.idPartida);
                    duelosPorUsuario.remove(duelo.idJ1, duelo);
                    duelosPorUsuario.remove(duelo.idJ2, duelo);
                } else
                {
                    duelosPorUsuario.remove(idUsuario, duelo);
                }
            }
        }
        return "OK|Saliste de la sala de duelo";
    }

    private static String buscarDuelo(int idUsuario, String username)
    {
        synchronized (LOCK_DUELO)
        {
            Map<Integer, Integer> borradorActual = new HashMap<>(obtenerBorrador(idUsuario));
            if (!borradorCompleto(borradorActual))
            {
                return "ERROR|Completa los 11 espacios de tu formacion 4-3-3 antes de buscar rival";
            }

            DueloActivo actual = duelosPorUsuario.get(idUsuario);
            if (actual != null && !actual.finalizado)
            {
                String rival = (actual.idJ1 == idUsuario) ? actual.userJ2 : actual.userJ1;
                return "OK|INICIADO|" + rival;
            }
            if (actual != null && actual.finalizado)
            {
                duelosPorUsuario.remove(idUsuario, actual);
            }
            if (esperandoId == idUsuario)
            {
                return "OK|ESPERANDO";
            }
            if (esperandoId == -1)
            {
                esperandoId = idUsuario;
                esperandoUser = username;
                return "OK|ESPERANDO";
            }

            Map<Integer, Integer> borradorRival = new HashMap<>(obtenerBorrador(esperandoId));
            if (!borradorCompleto(borradorRival))
            {
                esperandoId = -1;
                esperandoUser = null;
                return "ERROR|El borrador del rival esta incompleto. Intenta buscar de nuevo";
            }

            int idPartida = ConexionBD.crearPartidaConCartas(
                    esperandoId, idUsuario,
                    borradorRival, borradorActual);
            if (idPartida < 0)
            {
                return "ERROR|No se pudo guardar la alineacion en cartas_partida";
            }

            DueloActivo nuevo = new DueloActivo(idPartida, esperandoId, esperandoUser, idUsuario, username);
            duelosPorUsuario.put(esperandoId, nuevo);
            duelosPorUsuario.put(idUsuario, nuevo);
            String rival = esperandoUser;
            esperandoId = -1;
            esperandoUser = null;

            enviarAnuncioMulticast("DUELO INICIADO: " + rival + " vs " + username + "!");
            return "OK|INICIADO|" + rival;
        }
    }

    private static String cancelarDuelo(int idUsuario)
    {
        synchronized (LOCK_DUELO)
        {
            if (esperandoId == idUsuario)
            {
                esperandoId = -1;
                esperandoUser = null;
            }
        }
        return "OK|Busqueda cancelada";
    }

    private static String consultarEstadoDuelo(int idUsuario)
    {
        synchronized (LOCK_DUELO)
        {
            if (esperandoId == idUsuario)
            {
                return "OK|ESPERANDO";
            }
            DueloActivo d = duelosPorUsuario.get(idUsuario);
            if (d == null)
            {
                return "OK|SIN_DUELO";
            }

            boolean soyJ1 = (d.idJ1 == idUsuario);
            int miMarcador = soyJ1 ? d.marcadorJ1 : d.marcadorJ2;
            int rivalMarcador = soyJ1 ? d.marcadorJ2 : d.marcadorJ1;
            String rivalNombre = soyJ1 ? d.userJ2 : d.userJ1;
            Set<Integer> misUsadas = soyJ1 ? d.usadasJ1 : d.usadasJ2;

            String fase;
            String pista = "NINGUNA";
            if (d.finalizado)
            {
                fase = "FINALIZADO";
            } else if (d.idAtacanteActual == idUsuario)
            {
                fase = (d.cartaAtaque == null) ? "TU_ATACAS" : "ESPERA_DEFENSA";
            } else
            {
                if (d.cartaAtaque == null)
                {
                    fase = "ESPERA_ATAQUE";
                } else
                {
                    fase = "TU_DEFIENDES";
                    pista = d.atributoAtaque + "~" + d.cartaAtaque.posicion
                            + "~" + d.cartaAtaque.nacionalidad + "~" + d.cartaAtaque.liga;
                }
            }

            StringBuilder usadasTexto = new StringBuilder();
            for (Integer id : misUsadas)
            {
                if (usadasTexto.length() > 0)
                {
                    usadasTexto.append(",");
                }
                usadasTexto.append(id);
            }
            String usadasFinal = usadasTexto.length() == 0 ? "NINGUNA" : usadasTexto.toString();

            return "OK|EN_CURSO|" + Math.min(d.ronda, d.maxRondas) + "|" + d.maxRondas
                    + "|" + miMarcador + "|" + rivalMarcador
                    + "|" + rivalNombre + "|" + fase
                    + "|" + pista + "|" + d.ultimoResultado + "|" + usadasFinal;
        }
    }

    private static String procesarAtaque(int idUsuario, String idCartaStr, String atributoStr)
    {
        int idCarta;
        try
        {
            idCarta = Integer.parseInt(idCartaStr.trim());
        } catch (NumberFormatException e)
        {
            return "ERROR|ID de carta invalido";
        }

        String atributo = atributoStr.trim().toUpperCase();
        if (!atributo.equals("ATAQUE") && !atributo.equals("CONTROL") && !atributo.equals("DEFENSA"))
        {
            return "ERROR|Atributo invalido. Usa ATAQUE, CONTROL o DEFENSA";
        }

        synchronized (LOCK_DUELO)
        {
            DueloActivo d = duelosPorUsuario.get(idUsuario);
            if (d == null || d.finalizado)
            {
                return "ERROR|No tienes un duelo activo";
            }
            if (d.idAtacanteActual != idUsuario || d.cartaAtaque != null)
            {
                return "ERROR|No es tu turno de atacar";
            }
            ConexionBD.CartaBD carta = ConexionBD.obtenerCartaDePartida(d.idPartida, idUsuario, idCarta);
            if (carta == null)
            {
                return "ERROR|Esa carta no esta en tu alineacion de esta partida";
            }
            Set<Integer> usadas = (d.idJ1 == idUsuario) ? d.usadasJ1 : d.usadasJ2;
            if (usadas.contains(idCarta))
            {
                return "ERROR|Ya usaste esa carta en este duelo";
            }

            d.cartaAtaque = carta;
            d.atributoAtaque = atributo;
            usadas.add(idCarta);
            return "OK|Ataque enviado con " + carta.nombre + " (" + atributo + ")";
        }
    }

    private static String procesarDefensa(int idUsuario, String idCartaStr)
    {
        int idCarta;
        try
        {
            idCarta = Integer.parseInt(idCartaStr.trim());
        } catch (NumberFormatException e)
        {
            return "ERROR|ID de carta invalido";
        }

        synchronized (LOCK_DUELO)
        {
            DueloActivo d = duelosPorUsuario.get(idUsuario);
            if (d == null || d.finalizado)
            {
                return "ERROR|No tienes un duelo activo";
            }
            if (d.idAtacanteActual == idUsuario || d.cartaAtaque == null)
            {
                return "ERROR|No es tu turno de defender";
            }
            ConexionBD.CartaBD cartaDef = ConexionBD.obtenerCartaDePartida(d.idPartida, idUsuario, idCarta);
            if (cartaDef == null)
            {
                return "ERROR|Esa carta no esta en tu alineacion de esta partida";
            }
            Set<Integer> usadas = (d.idJ1 == idUsuario) ? d.usadasJ1 : d.usadasJ2;
            if (usadas.contains(idCarta))
            {
                return "ERROR|Ya usaste esa carta en este duelo";
            }
            usadas.add(idCarta);

            ConexionBD.CartaBD cartaAtq = d.cartaAtaque;
            int valorAtq;
            int valorDef;
            String etiquetaAtq;
            String etiquetaDef;

            if ("ATAQUE".equals(d.atributoAtaque))
            {
                valorAtq = cartaAtq.ataque;
                valorDef = cartaDef.defensa;
                etiquetaAtq = "ATQ " + valorAtq;
                etiquetaDef = "DEF " + valorDef;
            } else if ("CONTROL".equals(d.atributoAtaque))
            {
                valorAtq = cartaAtq.control;
                valorDef = cartaDef.control;
                etiquetaAtq = "CTR " + valorAtq;
                etiquetaDef = "CTR " + valorDef;
            } else
            {
                valorAtq = cartaAtq.defensa;
                valorDef = cartaDef.ataque;
                etiquetaAtq = "DEF " + valorAtq;
                etiquetaDef = "ATQ " + valorDef;
            }

            boolean atacanteEsJ1 = (d.idAtacanteActual == d.idJ1);
            String ganadorRonda;
            if (valorAtq > valorDef)
            {
                if (atacanteEsJ1)
                {
                    d.marcadorJ1++;
                    ganadorRonda = d.userJ1;
                } else
                {
                    d.marcadorJ2++;
                    ganadorRonda = d.userJ2;
                }
            } else if (valorDef > valorAtq)
            {
                if (atacanteEsJ1)
                {
                    d.marcadorJ2++;
                    ganadorRonda = d.userJ2;
                } else
                {
                    d.marcadorJ1++;
                    ganadorRonda = d.userJ1;
                }
            } else
            {
                ganadorRonda = "Empate";
            }

            d.ultimoResultado = "Ronda " + d.ronda + ": " + cartaAtq.nombre + " (" + etiquetaAtq + ") vs "
                    + cartaDef.nombre + " (" + etiquetaDef + ") -> Punto: " + ganadorRonda;

            d.cartaAtaque = null;
            d.atributoAtaque = null;
            d.ronda++;
            d.idAtacanteActual = atacanteEsJ1 ? d.idJ2 : d.idJ1;

            if (d.ronda > d.maxRondas)
            {
                d.finalizado = true;
                borradoresPorUsuario.remove(d.idJ1);
                borradoresPorUsuario.remove(d.idJ2);
                opcionesDraftPorUsuario.remove(d.idJ1);
                opcionesDraftPorUsuario.remove(d.idJ2);

                Integer idGanador = null;
                String resumenFinal;
                if (d.marcadorJ1 > d.marcadorJ2)
                {
                    idGanador = d.idJ1;
                    resumenFinal = d.userJ1 + " vencio a " + d.userJ2;
                } else if (d.marcadorJ2 > d.marcadorJ1)
                {
                    idGanador = d.idJ2;
                    resumenFinal = d.userJ2 + " vencio a " + d.userJ1;
                } else
                {
                    resumenFinal = d.userJ1 + " y " + d.userJ2 + " empataron";
                }

                boolean guardado = ConexionBD.registrarPartida(d.idPartida, d.idJ1, d.idJ2, idGanador, d.marcadorJ1, d.marcadorJ2);
                if (guardado)
                {
                    enviarAnuncioMulticast("RESULTADO GLOBAL: " + resumenFinal
                            + " (" + d.marcadorJ1 + "-" + d.marcadorJ2 + ")!");
                } else
                {
                    System.err.println("ERROR: No se pudo guardar en BD el resultado de la partida " + d.idPartida);
                    d.ultimoResultado += " [AVISO: Error al guardar resultado en BD]";
                }
            }

            return "OK|" + d.ultimoResultado;
        }
    }
}