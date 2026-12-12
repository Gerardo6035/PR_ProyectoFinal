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
import java.net.InetAddress;
import java.net.MulticastSocket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.function.Consumer;

public class PRProyCliente implements InterfazEfootball.Acciones
{
    private final InterfazEfootball vista = new InterfazEfootball(this);
    private final ServidorSeguro servidor = new ServidorSeguro();
    private final RedTiempoReal redTiempoReal = new RedTiempoReal();

    private String usuarioActual = "";
    private int victorias;
    private int derrotas;
    private int empates;
    private volatile boolean ocupado;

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
            redTiempoReal.iniciar(vista::actualizarAnuncio);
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
        vista.mostrarPagina("inicio");
        cargarRankingInicio();
    }

    @Override
    public void cerrarSesion()
    {
        detenerTodo();
        usuarioActual = "";
        vista.limpiarSesion();
        vista.mostrarLogin();
    }

    @Override
    public void cerrarCliente()
    {
        detenerTodo();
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

    private void actualizarEncabezado()
    {
        vista.actualizarPerfil(usuarioActual, victorias, empates, derrotas);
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

    private void detenerTodo()
    {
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

    //Red en tiempo real (MULTICAST)
    private static class RedTiempoReal
    {
        private static final String IP_GRUPO = "228.5.6.7";
        private static final int PUERTO_MULTICAST = 5004;

        private volatile boolean jugando = false;

        @SuppressWarnings("deprecation")
        private void iniciar(Consumer<String> alRecibirAnuncio)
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
        }

        private void detener()
        {
            jugando = false;
        }
    }
}
