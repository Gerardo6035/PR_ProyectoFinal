package cliente;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.MulticastSocket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.function.Consumer;

public class PRProyCliente implements InterfazEfootball.Acciones
{
    private final InterfazEfootball vista = new InterfazEfootball(this);
    private final ServidorSeguro servidor = new ServidorSeguro();
    private final RedTiempoReal redTiempoReal = new RedTiempoReal();
    private final List<Futbolista> futbolistas = new ArrayList<>();
    private final Map<Integer, Futbolista> formacionDuelo = new LinkedHashMap<>();
    private final Map<Integer, Futbolista> formacionDraft = new LinkedHashMap<>();
    private final Set<Integer> usadasEnDuelo = new HashSet<>();

    private String usuarioActual = "";
    private int victorias;
    private int derrotas;
    private int empates;
    private volatile boolean ocupado;
    private boolean monitoreandoDuelo;
    private String faseActualDuelo = "SIN_DUELO";
    private String atributoRespuestaDuelo = "";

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
        InterfazEfootball.iniciarEnEvento(() -> new PRProyCliente().iniciar());
    }

    private void iniciar()
    {
        vista.mostrar();
    }

    private static String obtenerServidorHost()
    {
        String host = System.getenv("SERVER_HOST");
        if (host == null || host.trim().isEmpty())
        {
            host = System.getProperty("SERVER_HOST");
        }
        return host == null || host.trim().isEmpty() ? "127.0.0.1" : host.trim();
    }

    @Override
    public void iniciarSesion(String usuario, String contrasena)
    {
        usuario = usuario.trim();
        contrasena = contrasena.trim();
        if (usuario.isEmpty() || contrasena.isEmpty())
        {
            vista.mostrarError("Escribe tu usuario y contraseña");
            return;
        }

        String usuarioLogin = usuario;
        vista.setLoginActivo(false);
        ejecutar("LOGIN|" + usuarioLogin + "|" + contrasena, respuesta ->
        {
            vista.setLoginActivo(true);
            if (!esRespuestaOk(respuesta))
            {
                vista.mostrarError(textoError(respuesta));
                return;
            }
            String[] datos = respuesta.split("\\|");
            if (datos.length < 6)
            {
                vista.mostrarError("Respuesta de login incompleta.");
                return;
            }
            usuarioActual = usuarioLogin;
            victorias = Integer.parseInt(datos[3]);
            derrotas = Integer.parseInt(datos[4]);
            empates = Integer.parseInt(datos[5]);
            actualizarEncabezado();
            redTiempoReal.iniciar(usuarioActual,
                    vista::actualizarAnuncio,
                    vista::actualizarEmote);
            vista.mostrarPrincipal();
            cargarRankingInicio();
        });
    }

    @Override
    public void registrarUsuario(String usuario, String contrasena)
    {
        usuario = usuario.trim();
        contrasena = contrasena.trim();
        if (usuario.isEmpty() || contrasena.isEmpty())
        {
            vista.mostrarError("Escribe un usuario y una contraseña");
            return;
        }
        if (usuario.length() > 50 || usuario.contains("|") || contrasena.contains("|"))
        {
            vista.mostrarError("Revisa el usuario y la contraseña e intenta de nuevo");
            return;
        }

        String usuarioNuevo = usuario;
        ejecutar("REGISTRO|" + usuarioNuevo + "|" + contrasena, respuesta ->
        {
            if (!esRespuestaOk(respuesta))
            {
                vista.mostrarError(textoError(respuesta));
                return;
            }
            vista.mostrarRegistroCompletado(usuarioNuevo);
        });
    }

    @Override
    public void irInicio()
    {
        detenerPollingDuelo();
        vista.mostrarPagina("inicio");
        cargarRankingInicio();
    }

    @Override
    public void irDraft()
    {
        detenerPollingDuelo();
        vista.mostrarPagina("draft");
        cargarBorrador();
    }

    @Override
    public void cargarCatalogo()
    {
        detenerPollingDuelo();
        vista.mostrarPagina("catalogo");
        ejecutar("JUGADORES", respuesta ->
        {
            if (!esRespuestaOk(respuesta))
            {
                vista.mostrarError(textoError(respuesta));
                return;
            }
            futbolistas.clear();
            String contenido = respuesta.substring(3);
            if (!contenido.isEmpty())
            {
                for (String registro : contenido.split(";"))
                {
                    Futbolista futbolista = parsearFutbolista(registro);
                    if (futbolista != null)
                    {
                        futbolistas.add(futbolista);
                    }
                }
            }
            vista.mostrarCatalogo(futbolistas);
        });
    }

    @Override
    public void abrirDuelo()
    {
        if (formacionDraft.size() != 11)
        {
            vista.mostrarError("Completa los 11 espacios del Draft antes de continuar");
            vista.mostrarPagina("draft");
            return;
        }
        vista.mostrarPagina("duelo");
        cargarFormacionDuelo();
        monitoreandoDuelo = true;
        vista.iniciarPolling();
        actualizarEstadoDuelo();
    }

    @Override
    public void buscarDuelo()
    {
        ejecutar("BUSCAR_DUELO", respuesta ->
        {
            if (!esRespuestaOk(respuesta))
            {
                vista.mostrarError(textoError(respuesta));
                return;
            }
            monitoreandoDuelo = true;
            vista.iniciarPolling();
            actualizarEstadoDuelo();
        });
    }

    @Override
    public void salirDeSalaDuelo()
    {
        detenerPollingDuelo();
        ejecutar("CANCELAR_DUELO", r1 -> ejecutar("SALIR_DUELO", r2 ->
        {
            faseActualDuelo = "SIN_DUELO";
            atributoRespuestaDuelo = "";
            usadasEnDuelo.clear();
            vista.setBotonBuscarHabilitado(true);
            vista.actualizarMarcadorDuelo("DUELO EN LINEA | Sin partida activa");
            vista.actualizarFaseDuelo("Presiona 'Buscar Duelo' para emparejarte con otro jugador");
            vista.actualizarPistaDuelo("Pista del rival: -");
            vista.actualizarUltimoResultado("Ultimo intercambio: -");
            if (formacionDraft.size() != 11)
            {
                formacionDuelo.clear();
                renderizarCartasDuelo();
                actualizarPerfil();
                irDraft();
                return;
            }
            renderizarCartasDuelo();
            actualizarPerfil();
        }));
    }

    @Override
    public void seleccionarEspacioDraft(int orden, String posicion)
    {
        Futbolista seleccionado = formacionDraft.get(orden);
        if (seleccionado != null)
        {
            vista.mostrarMensaje(seleccionado.nombre + " ya fue elegido y no se puede cambiar.", "Carta fija");
            return;
        }
        ejecutar("DRAFT|" + posicion + "|" + orden, respuesta ->
        {
            if (!esRespuestaOk(respuesta))
            {
                vista.mostrarError(textoError(respuesta));
                return;
            }
            List<Futbolista> opciones = new ArrayList<>();
            String contenido = respuesta.substring(3);
            if (!contenido.isEmpty())
            {
                for (String registro : contenido.split(";"))
                {
                    Futbolista futbolista = parsearFutbolista(registro);
                    if (futbolista != null && !repetidaEnOtroEspacio(futbolista.id, orden))
                    {
                        opciones.add(futbolista);
                    }
                }
            }
            vista.mostrarOpcionesDraft(orden, posicion, opciones);
        });
    }

    @Override
    public void elegirCartaDraft(int orden, Futbolista jugador)
    {
        if (formacionDraft.containsKey(orden))
        {
            return;
        }
        ejecutar("FORMACION|" + orden + "|" + jugador.id, respuesta ->
        {
            if (!esRespuestaOk(respuesta))
            {
                vista.mostrarError(textoError(respuesta));
                return;
            }
            formacionDraft.put(orden, jugador);
            vista.actualizarDraft(formacionDraft);
        });
    }

    @Override
    public void atacar(int idFutbolista, String atributo)
    {
        ejecutar("ATACAR|" + idFutbolista + "|" + atributo, respuesta ->
        {
            if (!esRespuestaOk(respuesta))
            {
                vista.mostrarError(textoError(respuesta));
            } else
            {
                actualizarEstadoDuelo();
            }
        });
    }

    @Override
    public void defender(int idFutbolista)
    {
        ejecutar("DEFENDER|" + idFutbolista, respuesta ->
        {
            if (!esRespuestaOk(respuesta))
            {
                vista.mostrarError(textoError(respuesta));
            } else
            {
                actualizarEstadoDuelo();
            }
        });
    }

    @Override
    public void enviarEmoji(String codigo)
    {
        redTiempoReal.enviarEmoji(usuarioActual, codigo);
    }

    @Override
    public void consultarDueloPeriodicamente()
    {
        if (monitoreandoDuelo && !ocupado)
        {
            actualizarEstadoDuelo();
        }
    }

    @Override
    public byte[] solicitarImagen(String ruta) throws IOException
    {
        String respuesta = servidor.solicitar("IMAGEN|" + ruta.trim());
        if (respuesta == null || !respuesta.startsWith("OKIMG|"))
        {
            return null;
        }
        try
        {
            return Base64.getDecoder().decode(respuesta.substring(6));
        } catch (IllegalArgumentException e)
        {
            throw new IOException("El servidor envio una imagen con formato invalido.", e);
        }
    }

    @Override
    public void cerrarSesion()
    {
        detenerTodo();
        usuarioActual = "";
        futbolistas.clear();
        formacionDuelo.clear();
        formacionDraft.clear();
        usadasEnDuelo.clear();
        faseActualDuelo = "SIN_DUELO";
        atributoRespuestaDuelo = "";
        vista.limpiarSesion();
        vista.mostrarLogin();
    }

    @Override
    public void cerrarCliente()
    {
        detenerTodo();
    }

    private void cargarBorrador()
    {
        ejecutar("BORRADOR", respuesta ->
        {
            if (!esRespuestaOk(respuesta))
            {
                vista.mostrarError(textoError(respuesta));
                return;
            }
            formacionDraft.clear();
            String contenido = respuesta.substring(3);
            if (!"VACIA".equalsIgnoreCase(contenido) && !contenido.isEmpty())
            {
                for (String registro : contenido.split(";"))
                {
                    int separador = registro.indexOf('~');
                    if (separador < 1)
                    {
                        continue;
                    }
                    try
                    {
                        int orden = Integer.parseInt(registro.substring(0, separador));
                        Futbolista jugador = parsearFutbolista(registro.substring(separador + 1));
                        if (orden >= 1 && orden <= 11 && jugador != null)
                        {
                            formacionDraft.put(orden, jugador);
                        }
                    } catch (NumberFormatException ignored)
                    {
                    }
                }
            }
            vista.actualizarDraft(formacionDraft);
        });
    }

    private void cargarFormacionDuelo()
    {
        ejecutar("EQUIPO_DUELO", respuesta ->
        {
            if (!esRespuestaOk(respuesta))
            {
                vista.mostrarError(textoError(respuesta));
                return;
            }
            formacionDuelo.clear();
            String contenido = respuesta.substring(3);
            if (!"VACIA".equalsIgnoreCase(contenido) && !contenido.isEmpty())
            {
                for (String registro : contenido.split(";"))
                {
                    int separador = registro.indexOf('~');
                    if (separador < 1)
                    {
                        continue;
                    }
                    try
                    {
                        int orden = Integer.parseInt(registro.substring(0, separador).trim());
                        Futbolista futbolista = parsearFutbolista(registro.substring(separador + 1));
                        if (orden >= 1 && orden <= 11 && futbolista != null)
                        {
                            formacionDuelo.put(orden, futbolista);
                        }
                    } catch (NumberFormatException ignored)
                    {
                    }
                }
            }
            renderizarCartasDuelo();
        });
    }

    private void cargarRankingInicio()
    {
        ejecutar("RANKING", respuesta ->
        {
            if (!esRespuestaOk(respuesta))
            {
                return;
            }
            List<String[]> registros = new ArrayList<>();
            String contenido = respuesta.substring(3);
            if (!contenido.isEmpty())
            {
                for (String registro : contenido.split(";"))
                {
                    String[] campos = registro.split("~");
                    if (campos.length == 4)
                    {
                        registros.add(campos);
                    }
                }
            }
            vista.actualizarRanking(registros);
        });
    }

    private void actualizarEstadoDuelo()
    {
        ejecutarSilencioso("ESTADO_DUELO", respuesta ->
        {
            if (!esRespuestaOk(respuesta))
            {
                return;
            }
            String[] partes = respuesta.split("\\|", -1);
            if (partes.length < 2)
            {
                return;
            }
            String estado = partes[1];
            if ("ESPERANDO".equals(estado))
            {
                boolean cambioFase = !"ESPERANDO".equals(faseActualDuelo);
                faseActualDuelo = "ESPERANDO";
                atributoRespuestaDuelo = "";
                vista.actualizarMarcadorDuelo("BUSCANDO RIVAL...");
                vista.actualizarFaseDuelo("Esperando a que otro cliente presione 'Buscar Duelo'.");
                vista.actualizarPistaDuelo("Pista del rival: -");
                vista.setBotonBuscarHabilitado(false);
                if (cambioFase)
                {
                    renderizarCartasDuelo();
                }
            } else if ("SIN_DUELO".equals(estado))
            {
                boolean veniaDePartida = !"SIN_DUELO".equals(faseActualDuelo)
                        && !"ESPERANDO".equals(faseActualDuelo);
                boolean cambioFase = !"SIN_DUELO".equals(faseActualDuelo);
                faseActualDuelo = "SIN_DUELO";
                atributoRespuestaDuelo = "";
                usadasEnDuelo.clear();
                vista.setBotonBuscarHabilitado(true);
                if (veniaDePartida)
                {
                    vista.actualizarMarcadorDuelo("DUELO EN LINEA | Sin partida activa");
                    vista.actualizarFaseDuelo("El duelo se cerro porque el rival salio. Presiona 'Buscar Duelo' para jugar otra vez.");
                    vista.actualizarPistaDuelo("Pista del rival: -");
                    vista.actualizarUltimoResultado("Ultimo intercambio: -");
                } else if (cambioFase)
                {
                    vista.actualizarMarcadorDuelo("DUELO EN LINEA | Sin partida activa");
                    vista.actualizarFaseDuelo("Presiona 'Buscar Duelo' para emparejarte con otro jugador");
                    vista.actualizarPistaDuelo("Pista del rival: -");
                    vista.actualizarUltimoResultado("Ultimo intercambio: -");
                }
                if (cambioFase)
                {
                    renderizarCartasDuelo();
                }
            } else if ("EN_CURSO".equals(estado) && partes.length >= 11)
            {
                vista.setBotonBuscarHabilitado(false);
                String ronda = partes[2];
                String maxRondas = partes[3];
                String miMarcador = partes[4];
                String rivalMarcador = partes[5];
                String rivalNombre = partes[6];
                String nuevaFase = partes[7];
                String pista = partes[8];
                if ("TU_DEFIENDES".equalsIgnoreCase(nuevaFase.trim()))
                {
                    String[] datosPista = pista.split("~");
                    atributoRespuestaDuelo = datosPista.length > 0
                            ? obtenerEstadisticaDeRespuesta(datosPista[0]) : "";
                } else
                {
                    atributoRespuestaDuelo = "";
                }
                String ultimoResultado = partes[9];
                String usadas = partes[10];
                usadasEnDuelo.clear();
                if (!"NINGUNA".equals(usadas) && !usadas.isEmpty())
                {
                    for (String id : usadas.split(","))
                    {
                        try
                        {
                            usadasEnDuelo.add(Integer.parseInt(id.trim()));
                        } catch (NumberFormatException ignored)
                        {
                        }
                    }
                }

                vista.actualizarMarcadorDuelo("Ronda " + ronda + "/" + maxRondas + "  |  " + usuarioActual
                        + " " + miMarcador + " - " + rivalMarcador + " " + rivalNombre);
                vista.actualizarUltimoResultado(ultimoResultado);
                if ("TU_ATACAS".equals(nuevaFase))
                {
                    vista.actualizarFaseDuelo("TU TURNO LANZA TU CARTA");
                    vista.actualizarPistaDuelo("Tu rival solo recibira pistas de tu carta hasta que responda.");
                } else if ("TU_DEFIENDES".equals(nuevaFase))
                {
                    vista.actualizarFaseDuelo("TU TURNO DE DEFENDER: analiza la pista del rival y responde con una carta.");
                    String[] datosPista = pista.split("~");
                    if (datosPista.length >= 4)
                    {
                        vista.actualizarPistaDuelo("PISTA DEL RIVAL -> Atributo: " + datosPista[0]
                                + " | Posicion: " + datosPista[1] + " | Nacionalidad: " + datosPista[2]
                                + " | Liga: " + datosPista[3]);
                    }
                } else if ("ESPERA_ATAQUE".equals(nuevaFase))
                {
                    vista.actualizarFaseDuelo("Esperando a que " + rivalNombre + " elija su ataque...");
                    vista.actualizarPistaDuelo("Pista del rival: pendiente...");
                } else if ("ESPERA_DEFENSA".equals(nuevaFase))
                {
                    vista.actualizarFaseDuelo("Ataque enviado. Esperando defensa de " + rivalNombre + "...");
                } else if ("FINALIZADO".equals(nuevaFase))
                {
                    vista.actualizarFaseDuelo("DUELO FINALIZADO! Marcador final: " + miMarcador + " - "
                            + rivalMarcador + ". Presiona 'Salir de sala' para armar un nuevo Draft.");
                    formacionDraft.clear();
                    vista.actualizarDraft(formacionDraft);
                    detenerPollingDuelo();
                    actualizarPerfil();
                }
                if (!nuevaFase.equals(faseActualDuelo) || "FINALIZADO".equals(nuevaFase))
                {
                    faseActualDuelo = nuevaFase;
                    renderizarCartasDuelo();
                }
            }
        });
    }

    private void actualizarPerfil()
    {
        ejecutarSilencioso("PERFIL", respuesta ->
        {
            if (esRespuestaOk(respuesta))
            {
                String[] datos = respuesta.split("\\|");
                if (datos.length >= 5)
                {
                    victorias = Integer.parseInt(datos[2]);
                    derrotas = Integer.parseInt(datos[3]);
                    empates = Integer.parseInt(datos[4]);
                    actualizarEncabezado();
                }
            }
        });
    }

    private void renderizarCartasDuelo()
    {
        vista.renderizarCartasDuelo(formacionDuelo, faseActualDuelo,
                usadasEnDuelo, atributoRespuestaDuelo);
    }

    private String obtenerEstadisticaDeRespuesta(String atributoAtaque)
    {
        String atributo = atributoAtaque == null ? "" : atributoAtaque.trim();
        if ("ATAQUE".equalsIgnoreCase(atributo))
        {
            return "DEFENSA";
        }
        if ("CONTROL".equalsIgnoreCase(atributo))
        {
            return "CONTROL";
        }
        if ("DEFENSA".equalsIgnoreCase(atributo))
        {
            return "ATAQUE";
        }
        return "";
    }

    private boolean repetidaEnOtroEspacio(int idFutbolista, int ordenActual)
    {
        for (Map.Entry<Integer, Futbolista> seleccion : formacionDraft.entrySet())
        {
            if (seleccion.getKey() != ordenActual && seleccion.getValue().id == idFutbolista)
            {
                return true;
            }
        }
        return false;
    }

    private Futbolista parsearFutbolista(String registro)
    {
        String[] campos = registro.split("~", -1);
        if (campos.length < 12)
        {
            return null;
        }
        try
        {
            return new Futbolista(Integer.parseInt(campos[0]), campos[1], campos[2], campos[3], campos[4],
                    campos[5].trim().toUpperCase(), Integer.parseInt(campos[6]), Integer.parseInt(campos[7]),
                    Integer.parseInt(campos[8]), Integer.parseInt(campos[9]), campos[10], campos[11]);
        } catch (NumberFormatException e)
        {
            return null;
        }
    }

    private void actualizarEncabezado()
    {
        vista.actualizarPerfil(usuarioActual, victorias, empates, derrotas);
    }

    private void detenerPollingDuelo()
    {
        monitoreandoDuelo = false;
        vista.detenerPolling();
    }

    private void ejecutar(String mensaje, Consumer<String> alCompletar)
    {
        if (ocupado)
        {
            return;
        }
        ocupado = true;
        vista.setOcupado(true);
        vista.ejecutarEnSegundoPlano(() ->
        {
            try
            {
                return servidor.solicitar(mensaje);
            } catch (IOException e)
            {
                return "ERROR|No se pudo comunicar con el servidor: " + e.getMessage();
            }
        }, respuesta ->
        {
            ocupado = false;
            vista.setOcupado(false);
            alCompletar.accept(respuesta);
        }, e ->
        {
            ocupado = false;
            vista.setOcupado(false);
            vista.mostrarError("Error al procesar solicitud: " + e.getMessage());
        });
    }

    private void ejecutarSilencioso(String mensaje, Consumer<String> alCompletar)
    {
        vista.ejecutarEnSegundoPlano(() ->
        {
            try
            {
                return servidor.solicitar(mensaje);
            } catch (IOException e)
            {
                return "ERROR|" + e.getMessage();
            }
        }, alCompletar, e -> { });
    }

    private void detenerTodo()
    {
        detenerPollingDuelo();
        redTiempoReal.detener();
        servidor.cerrar();
    }

    private boolean esRespuestaOk(String respuesta)
    {
        return respuesta != null && respuesta.regionMatches(true, 0, "OK|", 0, 3);
    }

    private String textoError(String respuesta)
    {
        if (respuesta == null)
        {
            return "El servidor no respondio.";
        }
        int separador = respuesta.indexOf('|');
        return separador >= 0 ? respuesta.substring(separador + 1) : respuesta;
    }

    static class Futbolista
    {
        final int id;
        final String nombre;
        final String nacionalidad;
        final String equipo;
        final String liga;
        final String posicion;
        final int valoracion;
        final int ataque;
        final int control;
        final int defensa;
        final String rareza;
        final String rutaImagen;

        Futbolista(int id, String nombre, String nacionalidad, String equipo, String liga,
                   String posicion, int valoracion, int ataque, int control, int defensa,
                   String rareza, String rutaImagen)
        {
            this.id = id;
            this.nombre = nombre;
            this.nacionalidad = nacionalidad;
            this.equipo = equipo;
            this.liga = liga;
            this.posicion = posicion;
            this.valoracion = valoracion;
            this.ataque = ataque;
            this.control = control;
            this.defensa = defensa;
            this.rareza = rareza;
            this.rutaImagen = rutaImagen;
        }
    }

    private static class ServidorSeguro
    {
        private static final int PUERTO_SSL = 5002;

        private SSLSocket socket;
        private BufferedReader in;
        private PrintWriter out;

        private synchronized String solicitar(String mensaje) throws IOException
        {
            try
            {
                if (socket == null || socket.isClosed())
                {
                    conectar();
                }
                out.println(mensaje.trim());
                if (out.checkError())
                {
                    throw new IOException("No se pudo enviar el mensaje al servidor.");
                }
                String respuesta = in.readLine();
                if (respuesta == null)
                {
                    throw new SocketException("El servidor cerro la conexion.");
                }
                return respuesta.trim();
            } catch (SSLException ssle)
            {
                System.err.println("Error SSL/TLS: " + ssle.getMessage());
                cerrar();
                throw ssle;
            } catch (IOException ioe)
            {
                System.err.println("Error durante la comunicacion segura: " + ioe.getMessage());
                cerrar();
                throw ioe;
            }
        }

        private void conectar() throws IOException
        {
            //Configurar TRUSTSTORE
            String contrasenaTruststore = System.getenv("TRUSTSTORE_PASSWORD");
            if (contrasenaTruststore == null || contrasenaTruststore.trim().isEmpty())
            {
                contrasenaTruststore = System.getProperty("TRUSTSTORE_PASSWORD");
            }
            if (contrasenaTruststore == null || contrasenaTruststore.trim().isEmpty())
            {
                contrasenaTruststore = cargarPropiedades().getProperty("pr.truststore_password");
            }
            if (contrasenaTruststore == null || contrasenaTruststore.trim().isEmpty())
            {
                throw new IOException("Configura TRUSTSTORE_PASSWORD o pr.truststore_password en config/pr.properties.");
            }

            System.setProperty("javax.net.ssl.trustStore", "config/truststore.jks");
            System.setProperty("javax.net.ssl.trustStorePassword", contrasenaTruststore.trim());

            SSLSocketFactory sf = (SSLSocketFactory) SSLSocketFactory.getDefault();
            socket = (SSLSocket) sf.createSocket(obtenerServidorHost(), PUERTO_SSL);
            socket.setEnabledProtocols(new String[]{"TLSv1.3", "TLSv1.2"});
            socket.startHandshake();

            System.out.println("Conexion segura establecida (SSL/TLS)");
            System.out.println("Cifrado usado: " + socket.getSession().getCipherSuite());

            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);

            String bienvenida = in.readLine();
            if (bienvenida == null)
            {
                throw new SocketException("El servidor no envio el mensaje de bienvenida.");
            }
        }

        private synchronized void cerrar()
        {
            try
            {
                if (socket != null)
                {
                    socket.close();
                    socket = null;
                }
            } catch (IOException ioe)
            {
                System.err.println("Error al cerrar socket seguro: " + ioe.getMessage());
            }
        }
    }

    //Red en tiempo real (MULTICAST + UDP UNICAST)
    private static class RedTiempoReal
    {
        private static final int PUERTO_UDP = 5003;
        private static final String IP_GRUPO = "228.5.6.7";
        private static final int PUERTO_MULTICAST = 5004;

        private volatile boolean jugando = false;
        private DatagramSocket socketEmojis;

        @SuppressWarnings("deprecation")
        private void iniciar(String usuario, Consumer<String> alRecibirAnuncio, Consumer<String> alRecibirEmote)
        {
            detener();
            jugando = true;

            //HILO 1: Escuchar anuncios globales (Multicast)
            Thread hiloRadio = new Thread(() ->
            {
                try (MulticastSocket msocket = new MulticastSocket(PUERTO_MULTICAST))
                {
                    InetAddress grupo = InetAddress.getByName(IP_GRUPO);
                    msocket.joinGroup(grupo);
                    msocket.setSoTimeout(1000);

                    byte[] buffer = new byte[1024];
                    DatagramPacket paquete = new DatagramPacket(buffer, buffer.length);

                    while (jugando)
                    {
                        try
                        {
                            msocket.receive(paquete);
                            String mensaje = new String(
                                    paquete.getData(),
                                    paquete.getOffset(),
                                    paquete.getLength(),
                                    StandardCharsets.UTF_8
                            ).trim();
                            alRecibirAnuncio.accept(mensaje);
                            paquete.setLength(buffer.length);
                        } catch (SocketTimeoutException ste)
                        {
                            //Vuelve a intentar mientras jugando sea true
                        }
                    }

                    msocket.leaveGroup(grupo);
                } catch (IOException e)
                {
                    if (jugando)
                    {
                        System.err.println("Error de conexion Multicast: " + e.getMessage());
                    }
                }
            });
            hiloRadio.start();

            //HILO 2: Escuchar y enviar emojis en partida (UDP Unicast)
            Thread hiloEmojis = new Thread(() ->
            {
                try
                {
                    socketEmojis = new DatagramSocket();
                    socketEmojis.setSoTimeout(1000);
                    enviarPaqueteUdp("REG_UDP|" + usuario);

                    byte[] bufferRecepcion = new byte[1024];
                    DatagramPacket paqueteRecepcion = new DatagramPacket(bufferRecepcion, bufferRecepcion.length);

                    while (jugando)
                    {
                        try
                        {
                            socketEmojis.receive(paqueteRecepcion);
                            String respuesta = new String(
                                    paqueteRecepcion.getData(),
                                    paqueteRecepcion.getOffset(),
                                    paqueteRecepcion.getLength(),
                                    StandardCharsets.UTF_8
                            ).trim();

                            String[] p = respuesta.split("\\|", 3);
                            if (p.length == 3 && "EMOTE".equalsIgnoreCase(p[0]))
                            {
                                alRecibirEmote.accept(p[1] + " -> " + p[2]);
                            }
                            paqueteRecepcion.setLength(bufferRecepcion.length);
                        } catch (SocketTimeoutException ste)
                        {
                            //Timeout normal para revisar la bandera jugando
                        }
                    }
                } catch (IOException ioe)
                {
                    if (jugando)
                    {
                        System.err.println("Error en canal UDP de emojis: " + ioe.getMessage());
                    }
                }
            });
            hiloEmojis.start();
        }

        private void enviarEmoji(String usuario, String codigo)
        {
            enviarPaqueteUdp("EMOTE|" + usuario + "|" + codigo);
        }

        private void enviarPaqueteUdp(String texto)
        {
            if (socketEmojis == null || socketEmojis.isClosed())
            {
                return;
            }
            try
            {
                InetAddress hostServer = InetAddress.getByName(obtenerServidorHost());
                byte[] datosEnvio = texto.getBytes(StandardCharsets.UTF_8);
                DatagramPacket paqueteEnvio = new DatagramPacket(
                        datosEnvio,
                        datosEnvio.length,
                        hostServer,
                        PUERTO_UDP
                );
                socketEmojis.send(paqueteEnvio);
            } catch (IOException ioe)
            {
                System.err.println("Error al enviar datagrama UDP: " + ioe.getMessage());
            }
        }

        private void detener()
        {
            jugando = false;
            if (socketEmojis != null && !socketEmojis.isClosed())
            {
                socketEmojis.close();
            }
        }
    }
}
