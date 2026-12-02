package server;

import java.io.*;
import javax.net.ssl.*;

public class PRProyServer {

    private static final int PUERTO_TCP = 5002;

    public static void main(String[] args) {

        // Configuracion de la llave (Keystore)
        System.setProperty("javax.net.ssl.keyStore", "config/keystore.jks");
        System.setProperty("javax.net.ssl.keyStorePassword", System.getenv("KEYSTORE_PASSWORD"));

        System.out.println("Servidor seguro inicializando (SSL/TLS)");

        try {
            // Crear servidor seguro
            SSLServerSocketFactory ssf = (SSLServerSocketFactory) SSLServerSocketFactory.getDefault();
            SSLServerSocket servidor = (SSLServerSocket) ssf.createServerSocket(PUERTO_TCP);

            System.out.println("Servidor seguro escuchando en el PUERTO_TCP: " +PUERTO_TCP);

            while (true) {
                SSLSocket cliente = (SSLSocket) servidor.accept();
                System.out.println("Nuevo cliente conectado: " +cliente.getInetAddress().getHostAddress());

                Thread hilo = new Thread(() -> atenderCliente(cliente));
                hilo.start();
            }

        }catch (IOException ioe) {
            System.err.println("Error al iniciar el SSLServerSocket " +ioe.getMessage());
        }
    }

    private static void atenderCliente(SSLSocket socket) {
        try (SSLSocket cliente = socket;
             BufferedReader entrada = new BufferedReader(new InputStreamReader(cliente.getInputStream()));
             PrintWriter salida = new PrintWriter(cliente.getOutputStream(), true)) {

            cliente.startHandshake();

            System.out.println("Handshake TLS exitoso. Conexion establecida con: " +cliente.getRemoteSocketAddress());

            // Cipher Suite
            System.out.println("Cipher Suite: " +cliente.getSession().getCipherSuite());

            salida.println("BIENVENIDO A EFOOTBALL BITS");

            String mensaje;
            while ((mensaje = entrada.readLine()) != null) {
                System.out.println("Mensaje recibido: " +mensaje);

                if ("salir".equalsIgnoreCase(mensaje.trim())) {
                    salida.println("Sesion segura finalizada por el servidor");
                    break;
                }

                salida.println("SERVIDOR RECIBIO: " +mensaje);
            }

        }catch (IOException ioe) {
            System.err.println("Error durante la sesion segura con el cliente " +ioe.getMessage());
        }
    }
}