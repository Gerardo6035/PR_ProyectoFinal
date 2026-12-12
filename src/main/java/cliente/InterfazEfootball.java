package cliente;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

//Construye y actualiza las ventanas y componentes Swing del cliente
public final class InterfazEfootball
{
    public interface Acciones
    {
        void iniciarSesion(String usuario, String contrasena);
        void registrarUsuario(String usuario, String contrasena);
        void irInicio();
        void cerrarSesion();
        void cerrarCliente();
    }

    private static final Color FONDO = new Color(8, 12, 25);
    private static final Color PANEL = new Color(20, 28, 47);
    private static final Color PANEL_CLARO = new Color(28, 39, 61);
    private static final Color AZUL = new Color(0, 157, 255);
    private static final Color AMARILLO = new Color(245, 194, 45);
    private static final Color TEXTO = new Color(241, 245, 250);
    private static final Color TEXTO_SUAVE = new Color(169, 183, 203);

    private final Acciones acciones;
    private final JFrame ventana = new JFrame("EFOOTBALL BITS");
    private final CardLayout paginas = new CardLayout();
    private final JPanel raiz = new JPanel(paginas);
    private final JLabel perfilEncabezado = new JLabel("Jugador | V:0 E:0 D:0");
    private final JLabel barraMulticast = new JLabel("[MULTICAST] Esperando anuncios globales...");

    private JTextField campoUsuario;
    private JPasswordField campoContrasena;
    private JButton botonLogin;
    private JButton botonRegistro;
    private JPanel contenidoPrincipal;
    private CardLayout paginasPrincipal;

    public InterfazEfootball(Acciones acciones)
    {
        this.acciones = acciones;
    }

    public static void iniciarEnEvento(Runnable inicio)
    {
        SwingUtilities.invokeLater(inicio);
    }

    public void mostrar()
    {
        ventana.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        ventana.setMinimumSize(new Dimension(980, 680));
        ventana.setSize(1180, 780);
        ventana.setLocationRelativeTo(null);
        ventana.setContentPane(raiz);
        ventana.addWindowListener(new WindowAdapter()
        {
            @Override
            public void windowClosed(WindowEvent e)
            {
                acciones.cerrarCliente();
            }
        });

        raiz.add(crearLogin(), "login");
        raiz.add(crearPaginaPrincipal(), "principal");
        paginas.show(raiz, "login");
        ventana.setVisible(true);
    }

    public void mostrarPrincipal()
    {
        paginas.show(raiz, "principal");
    }

    public void mostrarLogin()
    {
        campoContrasena.setText("");
        paginas.show(raiz, "login");
    }

    public void mostrarPagina(String pagina)
    {
        paginasPrincipal.show(contenidoPrincipal, pagina);
    }

    public void limpiarSesion()
    {
        campoContrasena.setText("");
        perfilEncabezado.setText("Jugador | V:0 E:0 D:0");
        barraMulticast.setText("[MULTICAST] Esperando anuncios globales...");
    }

    public void setLoginActivo(boolean activo)
    {
        botonLogin.setEnabled(activo);
    }

    public void mostrarRegistroCompletado(String usuario)
    {
        campoUsuario.setText(usuario);
        JOptionPane.showMessageDialog(ventana,
                "La cuenta se creo correctamente. Ya puedes iniciar sesion.",
                "Registro completado", JOptionPane.INFORMATION_MESSAGE);
    }

    public void setOcupado(boolean ocupado)
    {
        ventana.setCursor(Cursor.getPredefinedCursor(ocupado ? Cursor.WAIT_CURSOR : Cursor.DEFAULT_CURSOR));
        botonLogin.setEnabled(!ocupado);
        botonRegistro.setEnabled(!ocupado);
    }

    public void ejecutarEnSegundoPlano(Callable<String> tarea,
                                       Consumer<String> alCompletar,
                                       Consumer<Exception> alFallar)
    {
        new SwingWorker<String, Void>()
        {
            @Override
            protected String doInBackground() throws Exception
            {
                return tarea.call();
            }

            @Override
            protected void done()
            {
                try
                {
                    alCompletar.accept(get());
                } catch (Exception e)
                {
                    alFallar.accept(e);
                }
            }
        }.execute();
    }

    public void actualizarPerfil(String usuario, int victorias, int empates, int derrotas)
    {
        perfilEncabezado.setText(usuario + "  |  V:" + victorias + "  E:" + empates + "  D:" + derrotas);
    }

    public void actualizarAnuncio(String anuncio)
    {
        SwingUtilities.invokeLater(() -> barraMulticast.setText("[MULTICAST] " + anuncio));
    }

    public void actualizarRanking(List<String[]> registros)
    {
        JPanel pagina = buscarPagina("inicio");
        JPanel panelRanking = (JPanel) pagina.getClientProperty("ranking");
        panelRanking.removeAll();
        panelRanking.add(etiqueta("RANKING DE JUGADORES", 17, AMARILLO, true));
        panelRanking.add(Box.createVerticalStrut(12));
        if (registros.isEmpty())
        {
            panelRanking.add(etiqueta("Aun no hay registros.", 14, TEXTO_SUAVE, false));
        } else
        {
            int posicion = 1;
            for (String[] registro : registros)
            {
                panelRanking.add(etiqueta(posicion + ". " + registro[0] + "   |   V: " + registro[1]
                        + "  E: " + registro[3] + "  D: " + registro[2], 14, TEXTO, posicion == 1));
                panelRanking.add(Box.createVerticalStrut(6));
                posicion++;
            }
        }
        panelRanking.revalidate();
        panelRanking.repaint();
    }

    public void mostrarError(String mensaje)
    {
        JOptionPane.showMessageDialog(ventana, mensaje, "EFOOTBALL BITS", JOptionPane.ERROR_MESSAGE);
    }

    private JPanel crearLogin()
    {
        JPanel fondo = panel(FONDO);
        fondo.setLayout(new GridLayout(1, 2, 30, 0));
        fondo.setBorder(new EmptyBorder(70, 80, 70, 80));

        JPanel bienvenida = panel(FONDO);
        bienvenida.setLayout(new BoxLayout(bienvenida, BoxLayout.Y_AXIS));
        JLabel marca = etiqueta("EFOOTBALL", 17, AZUL, true);
        JLabel titulo = etiqueta("BITS", 64, TEXTO, true);
        JLabel frase = etiqueta("Elige en el Draft. Compite en Duelos.", 22, TEXTO_SUAVE, false);
        marca.setAlignmentX(Component.LEFT_ALIGNMENT);
        titulo.setAlignmentX(Component.LEFT_ALIGNMENT);
        frase.setAlignmentX(Component.LEFT_ALIGNMENT);
        bienvenida.add(Box.createVerticalGlue());
        bienvenida.add(marca);
        bienvenida.add(Box.createVerticalStrut(8));
        bienvenida.add(titulo);
        bienvenida.add(Box.createVerticalStrut(18));
        bienvenida.add(frase);
        bienvenida.add(Box.createVerticalGlue());

        JPanel formulario = panel(PANEL);
        formulario.setLayout(new BoxLayout(formulario, BoxLayout.Y_AXIS));
        formulario.setBorder(new EmptyBorder(34, 34, 34, 34));
        formulario.add(etiqueta("Iniciar sesion", 28, TEXTO, true));
        formulario.add(Box.createVerticalStrut(8));
        formulario.add(etiqueta("Entra para armar tu 11 ideal y retar a otro jugador.", 14, TEXTO_SUAVE, false));
        formulario.add(Box.createVerticalStrut(28));
        formulario.add(etiqueta("Usuario", 14, TEXTO, true));
        campoUsuario = campoTexto();
        formulario.add(campoUsuario);
        formulario.add(Box.createVerticalStrut(17));
        formulario.add(etiqueta("Contrasena", 14, TEXTO, true));
        campoContrasena = new JPasswordField();
        prepararCampo(campoContrasena);
        formulario.add(campoContrasena);
        formulario.add(Box.createVerticalStrut(24));
        botonLogin = boton("Entrar", AZUL, Color.WHITE);
        botonLogin.setAlignmentX(Component.LEFT_ALIGNMENT);
        botonLogin.addActionListener(e -> acciones.iniciarSesion(
                campoUsuario.getText().trim(), new String(campoContrasena.getPassword()).trim()));
        formulario.add(botonLogin);
        formulario.add(Box.createVerticalStrut(8));
        botonRegistro = boton("Crear cuenta", PANEL_CLARO, TEXTO);
        botonRegistro.setAlignmentX(Component.LEFT_ALIGNMENT);
        botonRegistro.addActionListener(e -> solicitarRegistro());
        formulario.add(botonRegistro);
        formulario.add(Box.createVerticalStrut(14));
        formulario.add(etiqueta("Conexion segura SSL/TLS + UDP + Multicast", 12, TEXTO_SUAVE, false));

        fondo.add(bienvenida);
        fondo.add(formulario);
        return fondo;
    }

    private void solicitarRegistro()
    {
        JTextField nuevoUsuario = campoTexto();
        nuevoUsuario.setText(campoUsuario.getText().trim());
        JPasswordField nuevaContrasena = new JPasswordField();
        prepararCampo(nuevaContrasena);
        JPasswordField confirmarContrasena = new JPasswordField();
        prepararCampo(confirmarContrasena);

        JPanel campos = new JPanel(new GridLayout(3, 2, 8, 8));
        campos.setBackground(PANEL);
        campos.add(etiqueta("Usuario", 14, TEXTO, true));
        campos.add(nuevoUsuario);
        campos.add(etiqueta("Contrasena", 14, TEXTO, true));
        campos.add(nuevaContrasena);
        campos.add(etiqueta("Confirmar contrasena", 14, TEXTO, true));
        campos.add(confirmarContrasena);

        int resultado = JOptionPane.showConfirmDialog(ventana, campos, "Crear cuenta",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (resultado != JOptionPane.OK_OPTION)
        {
            return;
        }

        String usuario = nuevoUsuario.getText().trim();
        String contrasena = new String(nuevaContrasena.getPassword()).trim();
        String confirmacion = new String(confirmarContrasena.getPassword()).trim();
        if (usuario.isEmpty() || contrasena.isEmpty() || confirmacion.isEmpty())
        {
            mostrarError("Completa todos los campos del registro.");
            return;
        }
        if (usuario.length() > 50)
        {
            mostrarError("El usuario no puede tener mas de 50 caracteres.");
            return;
        }
        if (usuario.contains("|") || contrasena.contains("|"))
        {
            mostrarError("El usuario y la contrasena no pueden contener el caracter |.");
            return;
        }
        if (!contrasena.equals(confirmacion))
        {
            mostrarError("Las contrasenas no coinciden.");
            return;
        }
        acciones.registrarUsuario(usuario, contrasena);
    }

    private JPanel crearPaginaPrincipal()
    {
        JPanel principal = panel(FONDO);
        principal.setLayout(new BorderLayout());

        JPanel zonaSuperior = panel(new Color(5, 8, 17));
        zonaSuperior.setLayout(new BorderLayout());
        zonaSuperior.add(crearEncabezado(), BorderLayout.NORTH);

        JPanel ticker = panel(new Color(14, 30, 52));
        ticker.setBorder(new EmptyBorder(6, 24, 6, 24));
        ticker.setLayout(new BorderLayout());
        barraMulticast.setForeground(new Color(99, 222, 208));
        barraMulticast.setFont(new Font("Dialog", Font.BOLD, 12));
        ticker.add(barraMulticast, BorderLayout.WEST);
        zonaSuperior.add(ticker, BorderLayout.SOUTH);
        principal.add(zonaSuperior, BorderLayout.NORTH);

        paginasPrincipal = new CardLayout();
        contenidoPrincipal = panel(FONDO);
        contenidoPrincipal.setLayout(paginasPrincipal);
        contenidoPrincipal.add(crearInicio(), "inicio");
        principal.add(contenidoPrincipal, BorderLayout.CENTER);
        return principal;
    }

    private JPanel crearEncabezado()
    {
        JPanel encabezado = panel(new Color(5, 8, 17));
        encabezado.setLayout(new BorderLayout(20, 0));
        encabezado.setBorder(new EmptyBorder(12, 24, 12, 24));
        encabezado.add(etiqueta("EFOOTBALL BITS", 18, TEXTO, true), BorderLayout.WEST);

        JPanel navegacion = panel(new Color(5, 8, 17));
        JButton btnInicio = boton("Inicio", PANEL_CLARO, TEXTO);
        JButton btnDraft = boton("Draft", PANEL_CLARO, TEXTO);
        JButton btnCatalogo = boton("Futbolistas", PANEL_CLARO, TEXTO);
        JButton btnDuelo = boton("Duelo", AZUL, Color.WHITE);
        btnInicio.addActionListener(e -> acciones.irInicio());
        btnDraft.setEnabled(false);
        btnDraft.setToolTipText("Se habilita en el siguiente avance");
        btnCatalogo.setEnabled(false);
        btnCatalogo.setToolTipText("Se habilita en el siguiente avance");
        btnDuelo.setEnabled(false);
        btnDuelo.setToolTipText("Se habilita en el siguiente avance");
        navegacion.add(btnInicio);
        navegacion.add(btnDraft);
        navegacion.add(btnCatalogo);
        navegacion.add(btnDuelo);
        encabezado.add(navegacion, BorderLayout.CENTER);

        JPanel derecha = panel(new Color(5, 8, 17));
        perfilEncabezado.setForeground(AMARILLO);
        perfilEncabezado.setFont(new Font("Dialog", Font.BOLD, 14));
        derecha.add(perfilEncabezado);
        JButton salir = boton("Salir", new Color(48, 56, 73), TEXTO);
        salir.addActionListener(e -> acciones.cerrarSesion());
        derecha.add(salir);
        encabezado.add(derecha, BorderLayout.EAST);
        return encabezado;
    }

    private JPanel crearInicio()
    {
        JPanel pagina = panel(FONDO);
        pagina.setName("inicio");
        pagina.setLayout(new BorderLayout(0, 20));
        pagina.setBorder(new EmptyBorder(26, 34, 30, 34));

        JPanel hero = panel(new Color(14, 49, 69));
        hero.setLayout(new BoxLayout(hero, BoxLayout.Y_AXIS));
        hero.setBorder(new EmptyBorder(28, 34, 28, 34));
        hero.add(etiqueta("MODO DRAFT Y DUELOS", 13, new Color(99, 222, 208), true));
        hero.add(Box.createVerticalStrut(10));
        hero.add(etiqueta("Arma tu 11 ideal y compite en vivo", 32, TEXTO, true));
        hero.add(Box.createVerticalStrut(8));
        hero.add(etiqueta("Completa los 11 espacios de tu formación 4-3-3 antes de buscar rival.",
                15, TEXTO_SUAVE, false));
        hero.add(Box.createVerticalStrut(18));
        JButton irDraft = boton("Ir al Draft", AZUL, Color.WHITE);
        irDraft.setAlignmentX(Component.LEFT_ALIGNMENT);
        irDraft.setEnabled(false);
        hero.add(irDraft);

        JPanel centro = new JPanel(new GridLayout(1, 2, 18, 0));
        centro.setOpaque(false);
        JPanel accesos = new JPanel(new GridLayout(1, 1, 0, 14));
        accesos.setOpaque(false);
        accesos.add(crearAcceso("DUELO POR TURNOS",
                "Enfrentate a otro usuario usando pistas parciales y emojis por UDP.",
                "Entrar a Duelo", null));

        JPanel panelRanking = panel(PANEL);
        panelRanking.setName("ranking");
        panelRanking.setLayout(new BoxLayout(panelRanking, BoxLayout.Y_AXIS));
        panelRanking.setBorder(new EmptyBorder(22, 24, 22, 24));
        panelRanking.add(etiqueta("RANKING DE JUGADORES", 17, AMARILLO, true));
        pagina.putClientProperty("ranking", panelRanking);
        centro.add(accesos);
        centro.add(panelRanking);
        pagina.add(hero, BorderLayout.NORTH);
        pagina.add(centro, BorderLayout.CENTER);
        return pagina;
    }

    private JPanel crearAcceso(String titulo, String descripcion, String textoBoton, Runnable accion)
    {
        JPanel acceso = panel(PANEL);
        acceso.setLayout(new BoxLayout(acceso, BoxLayout.Y_AXIS));
        acceso.setBorder(new EmptyBorder(20, 22, 20, 22));
        acceso.add(etiqueta(titulo, 16, AZUL, true));
        acceso.add(Box.createVerticalStrut(8));
        acceso.add(etiqueta(descripcion, 13, TEXTO_SUAVE, false));
        acceso.add(Box.createVerticalGlue());
        JButton btn = boton(textoBoton, PANEL_CLARO, TEXTO);
        btn.setAlignmentX(Component.LEFT_ALIGNMENT);
        if (accion != null)
        {
            btn.addActionListener(e -> accion.run());
        } else
        {
            btn.setEnabled(false);
        }
        acceso.add(btn);
        return acceso;
    }

    private JPanel buscarPagina(String nombre)
    {
        for (Component componente : contenidoPrincipal.getComponents())
        {
            if (nombre.equals(componente.getName()))
            {
                return (JPanel) componente;
            }
        }
        throw new IllegalStateException("No se encontro la pagina " + nombre);
    }

    private JTextField campoTexto()
    {
        JTextField campo = new JTextField();
        prepararCampo(campo);
        return campo;
    }

    private void prepararCampo(JComponent campo)
    {
        campo.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        campo.setPreferredSize(new Dimension(300, 42));
        campo.setBackground(new Color(11, 17, 30));
        campo.setForeground(TEXTO);
        campo.setFont(new Font("Dialog", Font.PLAIN, 15));
        campo.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(54, 70, 94)),
                new EmptyBorder(8, 10, 8, 10)));
    }

    private JButton boton(String texto, Color fondo, Color color)
    {
        JButton boton = new JButton(texto);
        boton.setFocusPainted(false);
        boton.setBackground(fondo);
        boton.setForeground(color);
        boton.setFont(new Font("Dialog", Font.BOLD, 13));
        boton.setBorder(new EmptyBorder(9, 14, 9, 14));
        return boton;
    }

    private JLabel etiqueta(String texto, int tamano, Color color, boolean negrita)
    {
        JLabel etiqueta = new JLabel(texto);
        etiqueta.setForeground(color);
        etiqueta.setFont(new Font("Dialog", negrita ? Font.BOLD : Font.PLAIN, tamano));
        return etiqueta;
    }

    private JPanel panel(Color color)
    {
        JPanel panel = new JPanel();
        panel.setBackground(color);
        return panel;
    }
}
