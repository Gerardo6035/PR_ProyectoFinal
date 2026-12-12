package cliente;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.DatagramPacket;
import java.net.InetAddress;
import java.net.MulticastSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

public class PRProyMonitor
{
    //Conexion TCP estandar al servidor
    private static final int PUERTO_TCP = 5001;

    //Canal Multicast para escuchar eventos globales en tiempo real
    private static final String IP_GRUPO = "228.5.6.7";
    private static final int PUERTO_MULTICAST = 5004;

    private static volatile boolean activo = true;

    private static String obtenerServidorHost()
    {
        String host = System.getenv("SERVER_HOST");
        if (host == null || host.trim().isEmpty())
        {
            host = System.getProperty("SERVER_HOST");
        }
        return host == null || host.trim().isEmpty() ? "127.0.0.1" : host.trim();
    }

    @SuppressWarnings("deprecation")
    public static void main(String[] args)
    {
        String hostServidor = obtenerServidorHost();
        System.out.println("INICIANDO CLIENTE MONITOR (ESPECTADOR) EFOOTBALL BITS...");
        System.out.println("Conectando al servidor en " + hostServidor + ":" + PUERTO_TCP);

        //HILO 1: Escuchar anuncios globales en vivo (Multicast)
        Thread hiloRadio = new Thread(() ->
        {
            try (MulticastSocket msocket = new MulticastSocket(PUERTO_MULTICAST))
            {
                InetAddress grupo = InetAddress.getByName(IP_GRUPO);
                msocket.joinGroup(grupo);
                msocket.setSoTimeout(1000);

                byte[] buffer = new byte[1024];
                DatagramPacket paquete = new DatagramPacket(buffer, buffer.length);

                while (activo)
                {
                    try
                    {
                        msocket.receive(paquete);
                        String anuncio = new String(
                                paquete.getData(),
                                paquete.getOffset(),
                                paquete.getLength(),
                                StandardCharsets.UTF_8
                        ).trim();

                        System.out.println("\n[EVENTO EN VIVO - MULTICAST] " + anuncio);
                        System.out.print("Tu comando (RANKING, DUELOS, SALIR): ");
                        paquete.setLength(buffer.length);
                    } catch (SocketTimeoutException ste)
                    {
                        //Reintenta mientras activo sea true
                    }
                }

                msocket.leaveGroup(grupo);
            } catch (IOException e)
            {
                if (activo)
                {
                    System.err.println("Error en canal Multicast del monitor: " + e.getMessage());
                }
            }
        });
        hiloRadio.start();

        //HILO PRINCIPAL: Consultas por TCP estandar (ServerSocket puerto 5001)
        try (
                Socket socket = new Socket(hostServidor, PUERTO_TCP);
                PrintWriter salida = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
                BufferedReader entrada = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                Scanner teclado = new Scanner(System.in)
        )
        {
            System.out.println("Conexion TCP estandar establecida con el servidor.\n");

            String mensajeBienvenida = entrada.readLine();
            System.out.println("Servidor: " + mensajeBienvenida);

            while (activo)
            {
                System.out.print("\nTu comando (RANKING, DUELOS, SALIR): ");
                String comandoEnviado = teclado.nextLine().trim();

                if (comandoEnviado.isEmpty())
                {
                    continue;
                }

                salida.println(comandoEnviado);

                String respuestaServidor = entrada.readLine();
                if (respuestaServidor == null)
                {
                    System.out.println("El servidor cerro la conexion.");
                    activo = false;
                    break;
                }

                mostrarRespuestaFormateada(comandoEnviado, respuestaServidor);

                if ("SALIR".equalsIgnoreCase(comandoEnviado))
                {
                    activo = false;
                    break;
                }
            }
        } catch (IOException e)
        {
            System.err.println("Error del cliente monitor TCP: " + e.getMessage());
            activo = false;
        }

        System.out.println("MONITOR FINALIZADO.");
    }

    private static void mostrarRespuestaFormateada(String comando, String respuesta)
    {
        if (!respuesta.startsWith("OK|"))
        {
            System.out.println("Servidor: " + respuesta);
            return;
        }

        String contenido = respuesta.substring(3);
        if ("RANKING".equalsIgnoreCase(comando))
        {
            System.out.println("\n--- RANKING GENERAL EFOOTBALL BITS ---");
            if (contenido.isEmpty())
            {
                System.out.println("Aun no hay jugadores registrados.");
            } else
            {
                int pos = 1;
                for (String reg : contenido.split(";"))
                {
                    String[] c = reg.split("~");
                    if (c.length == 4)
                    {
                        System.out.println(pos + ". " + c[0]
                                + " | Victorias: " + c[1]
                                + " | Empates: " + c[3]
                                + " | Derrotas: " + c[2]);
                        pos++;
                    }
                }
            }
        } else if ("DUELOS".equalsIgnoreCase(comando))
        {
            System.out.println("\n--- DUELOS ACTIVOS EN ESTE MOMENTO ---");
            for (String duelo : contenido.split(";"))
            {
                System.out.println(" * " + duelo);
            }
        } else
        {
            System.out.println("Respuesta: " + contenido);
        }
    }
}