package cliente;

import java.io.*;
import javax.net.ssl.*;
import java.util.Scanner;

public class PRProyCliente {
    private static final String SERVIDOR_IP = "127.0.0.1";
    private static final  int PUERTO_TCP = 5002;
    public static void main(String[] args) {
        // Configurar TrustStore (Almacen de Confianza)
        System.setProperty("javax.net.ssl.trustStore", "config/truststore.jks");
        System.setProperty("javax.net.ssl.trustStorePassword", System.getenv("TRUSTSTORE_PASSWORD"));

        System.out.println("Cliente seguro EFOOTBALL BITS iniciado");

        try {
            // Crear Socket Seguro
            SSLSocketFactory sf = (SSLSocketFactory) SSLSocketFactory.getDefault();

            try (SSLSocket socket = (SSLSocket) sf.createSocket(SERVIDOR_IP, PUERTO_TCP);
                 PrintWriter salida = new PrintWriter(socket.getOutputStream(), true);
                 BufferedReader entrada = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                 Scanner scanner = new Scanner(System.in)) {

                System.out.println("Conexion segura establecida");
                socket.startHandshake();
                System.out.println("Cifrado usado: " +socket.getSession().getCipherSuite());

                String bienvenida = entrada.readLine();
                System.out.println("Servidor: " +bienvenida);

                while (true) {
                    System.out.print("\nEscribe un mensaje o SALIR: ");
                    String mensaje = scanner.nextLine();

                    salida.println(mensaje);

                    String respuesta = entrada.readLine();
                    System.out.println("Respuesta del servidor: " +respuesta);

                    if ("salir".equalsIgnoreCase(mensaje.trim())) {
                        break;
                    }
                }
            }
        } catch (IOException ioe) {
            System.err.println("ERROR de comunicacion segura: " +ioe.getMessage());
        }
    }
}