package cliente;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
        void irDraft();
        void cargarCatalogo();
        void abrirDuelo();
        void buscarDuelo();
        void salirDeSalaDuelo();
        void seleccionarEspacioDraft(int orden, String posicion);
        void elegirCartaDraft(int orden, PRProyCliente.Futbolista futbolista);
        void atacar(int idFutbolista, String atributo);
        void defender(int idFutbolista);
        void enviarEmoji(String codigo);
        void cerrarSesion();
        void cerrarCliente();
        void consultarDueloPeriodicamente();
        byte[] solicitarImagen(String ruta) throws IOException;
    }

    private static final Color FONDO = new Color(8, 12, 25);
    private static final Color PANEL = new Color(20, 28, 47);
    private static final Color PANEL_CLARO = new Color(28, 39, 61);
    private static final Color AZUL = new Color(0, 157, 255);
    private static final Color AMARILLO = new Color(245, 194, 45);
    private static final Color VERDE = new Color(46, 204, 113);
    private static final Color ROJO = new Color(231, 76, 60);
    private static final Color COLOR_ATAQUE = new Color(215, 54, 61);
    private static final Color COLOR_CONTROL = new Color(0, 126, 220);
    private static final Color COLOR_DEFENSA = new Color(0, 155, 78);
    private static final Color TEXTO = new Color(241, 245, 250);
    private static final Color TEXTO_SUAVE = new Color(169, 183, 203);

    private static final String[] POSICIONES_FORMACION =
            {"PT", "CT", "CT", "CT", "CT", "MC", "MC", "MC", "EI", "DC", "ED"};

    private final Acciones acciones;
    private final JFrame ventana = new JFrame("EFOOTBALL BITS");
    private final CardLayout paginas = new CardLayout();
    private final JPanel raiz = new JPanel(paginas);
    private final Map<String, ImageIcon> cacheImagenes = new HashMap<>();
    private final JLabel perfilEncabezado = new JLabel("Jugador | V:0 E:0 D:0");
    private final JLabel barraMulticast = new JLabel("[MULTICAST] Esperando anuncios globales...");
    private final JLabel lblEmoteUdp = new JLabel("[UDP EMOJIS] Envia una reaccion rapida en partida...");

    private JTextField campoUsuario;
    private JPasswordField campoContrasena;
    private JButton botonLogin;
    private JButton botonRegistro;
    private JPanel contenidoPrincipal;
    private CardLayout paginasPrincipal;
    private CampoFutbol campoDraft;
    private JLabel lblProgresoDraft;
    private JButton btnIrDueloDraft;
    private JLabel lblMarcadorDuelo;
    private JLabel lblFaseDuelo;
    private JLabel lblPistaRival;
    private JLabel lblUltimoResultado;
    private JPanel panelCartasDuelo;
    private JButton btnBuscarDuelo;
    private Timer timerDuelo;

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
                if (timerDuelo != null)
                {
                    timerDuelo.stop();
                }
                acciones.cerrarCliente();
            }
        });

        timerDuelo = new Timer(1200, e -> acciones.consultarDueloPeriodicamente());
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
        lblEmoteUdp.setText("[UDP EMOJIS] Envia una reaccion rapida en partida...");
        actualizarDraft(Map.of());
        renderizarCartasDuelo(Map.of(), "SIN_DUELO", Set.of(), "");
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

    public void iniciarPolling()
    {
        if (timerDuelo != null && !timerDuelo.isRunning())
        {
            timerDuelo.start();
        }
    }

    public void detenerPolling()
    {
        if (timerDuelo != null)
        {
            timerDuelo.stop();
        }
    }

    public void actualizarPerfil(String usuario, int victorias, int empates, int derrotas)
    {
        perfilEncabezado.setText(usuario + "  |  V:" + victorias + "  E:" + empates + "  D:" + derrotas);
    }

    public void actualizarAnuncio(String anuncio)
    {
        SwingUtilities.invokeLater(() -> barraMulticast.setText("[MULTICAST] " + anuncio));
    }

    public void actualizarEmote(String emote)
    {
        SwingUtilities.invokeLater(() -> lblEmoteUdp.setText("[UDP EN VIVO] " + emote));
    }

    public void actualizarDraft(Map<Integer, PRProyCliente.Futbolista> formacion)
    {
        if (campoDraft == null)
        {
            return;
        }
        campoDraft.removeAll();
        campoDraft.add(crearColumnaDraft("PORTERÍA", formacion, 1));
        campoDraft.add(crearColumnaDraft("DEFENSAS", formacion, 2, 3, 4, 5));
        campoDraft.add(crearColumnaDraft("MEDIOCAMPO", formacion, 6, 7, 8));
        campoDraft.add(crearColumnaDraft("ATAQUE", formacion, 9, 10, 11));
        int completos = formacion.size();
        lblProgresoDraft.setText(completos + " / 11 espacios completos");
        btnIrDueloDraft.setEnabled(completos == 11);
        campoDraft.revalidate();
        campoDraft.repaint();
    }

    public void mostrarOpcionesDraft(int orden, String posicion,
                                     List<PRProyCliente.Futbolista> opciones)
    {
        JDialog dialogo = new JDialog(ventana, "Elige " + posicion + " para el espacio " + orden, true);
        JPanel panelOpciones = new JPanel(new GridLayout(0, 3, 12, 12));
        panelOpciones.setBackground(FONDO);
        if (opciones.isEmpty())
        {
            panelOpciones.add(etiqueta("No hay futbolistas disponibles para esta posición.",
                    15, TEXTO_SUAVE, false));
        }
        for (PRProyCliente.Futbolista jugador : opciones)
        {
            panelOpciones.add(crearCarta(jugador, "Asignar al espacio " + orden, AZUL,
                    () ->
                    {
                        dialogo.dispose();
                        acciones.elegirCartaDraft(orden, jugador);
                    }));
        }
        JScrollPane scroll = new JScrollPane(panelOpciones);
        prepararScroll(scroll);
        dialogo.add(scroll);
        dialogo.setSize(900, 600);
        dialogo.setLocationRelativeTo(ventana);
        dialogo.setVisible(true);
    }

    public void mostrarCatalogo(List<PRProyCliente.Futbolista> futbolistas)
    {
        JPanel pagina = buscarPagina("catalogo");
        JPanel rejilla = (JPanel) pagina.getClientProperty("rejilla");
        rejilla.removeAll();
        for (PRProyCliente.Futbolista futbolista : futbolistas)
        {
            rejilla.add(crearCartaCatalogo(futbolista));
        }
        rejilla.revalidate();
        rejilla.repaint();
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

    public void actualizarMarcadorDuelo(String texto)
    {
        lblMarcadorDuelo.setText(texto);
    }

    public void actualizarFaseDuelo(String texto)
    {
        lblFaseDuelo.setText(texto);
    }

    public void actualizarPistaDuelo(String texto)
    {
        lblPistaRival.setText(texto);
    }

    public void actualizarUltimoResultado(String texto)
    {
        lblUltimoResultado.setText(texto);
    }

    public void setBotonBuscarHabilitado(boolean habilitado)
    {
        btnBuscarDuelo.setEnabled(habilitado);
    }

    public void renderizarCartasDuelo(Map<Integer, PRProyCliente.Futbolista> equipo,
                                      String fase, Set<Integer> usadas, String atributoRespuesta)
    {
        panelCartasDuelo.removeAll();
        if (equipo.isEmpty())
        {
            panelCartasDuelo.add(etiqueta("No tienes cartas. Ve al Draft primero.", 16, TEXTO_SUAVE, false));
        } else
        {
            panelCartasDuelo.add(crearColumnaDuelo("PORTERÍA", equipo, fase, usadas, atributoRespuesta, 1));
            panelCartasDuelo.add(crearColumnaDuelo("DEFENSAS", equipo, fase, usadas, atributoRespuesta, 2, 3, 4, 5));
            panelCartasDuelo.add(crearColumnaDuelo("MEDIOCAMPO", equipo, fase, usadas, atributoRespuesta, 6, 7, 8));
            panelCartasDuelo.add(crearColumnaDuelo("ATAQUE", equipo, fase, usadas, atributoRespuesta, 9, 10, 11));
        }
        panelCartasDuelo.revalidate();
        panelCartasDuelo.repaint();
    }

    private JPanel crearColumnaDuelo(String titulo,
                                     Map<Integer, PRProyCliente.Futbolista> equipo,
                                     String fase, Set<Integer> usadas, String atributoRespuesta,
                                     int... ordenes)
    {
        JPanel columna = new JPanel();
        columna.setOpaque(false);
        columna.setLayout(new BoxLayout(columna, BoxLayout.Y_AXIS));
        JLabel encabezado = etiqueta(titulo, 12, TEXTO, true);
        encabezado.setAlignmentX(Component.CENTER_ALIGNMENT);
        columna.add(encabezado);
        columna.add(Box.createVerticalStrut(6));
        columna.add(Box.createVerticalGlue());
        for (int i = 0; i < ordenes.length; i++)
        {
            JButton espacio = crearEspacioDuelo(ordenes[i], equipo.get(ordenes[i]), fase,
                    usadas, atributoRespuesta);
            espacio.setAlignmentX(Component.CENTER_ALIGNMENT);
            columna.add(espacio);
            if (i < ordenes.length - 1)
            {
                columna.add(Box.createVerticalStrut(5));
            }
        }
        columna.add(Box.createVerticalGlue());
        return columna;
    }

    private JButton crearEspacioDuelo(int orden, PRProyCliente.Futbolista jugador,
                                     String fase, Set<Integer> usadas, String atributoRespuesta)
    {
        String posicion = POSICIONES_FORMACION[orden - 1];
        boolean usada = jugador != null && usadas.contains(jugador.id);
        String faseActual = fase == null ? "" : fase.trim();
        boolean puedeAtacar = "TU_ATACAS".equalsIgnoreCase(faseActual) && !usada;
        boolean faseDefensa = "TU_DEFIENDES".equalsIgnoreCase(faseActual);
        boolean puedeDefender = faseDefensa && !usada;

        JButton cuadro = new JButton()
        {
            @Override
            public void paint(Graphics graphics)
            {
                super.paint(graphics);
                if (usada)
                {
                    Graphics2D g = (Graphics2D) graphics.create();
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setColor(new Color(8, 12, 25, 165));
                    g.fillRect(0, 0, getWidth(), getHeight());

                    g.setColor(new Color(231, 76, 60, 215));
                    int bandaAlto = 24;
                    int bandaY = (getHeight() - bandaAlto) / 2;
                    g.fillRect(4, bandaY, getWidth() - 8, bandaAlto);

                    g.setColor(Color.WHITE);
                    g.setFont(new Font("Dialog", Font.BOLD, 12));
                    String textoUsada = "USADA";
                    int textoX = (getWidth() - g.getFontMetrics().stringWidth(textoUsada)) / 2;
                    int textoY = bandaY + ((bandaAlto + g.getFontMetrics().getAscent()) / 2) - 2;
                    g.drawString(textoUsada, textoX, textoY);
                    g.dispose();
                }
            }
        };
        cuadro.setLayout(new BorderLayout(0, 3));
        cuadro.setOpaque(true);
        cuadro.setBackground(usada ? new Color(36, 43, 56) : PANEL_CLARO);
        cuadro.setFocusPainted(false);
        cuadro.setPreferredSize(new Dimension(166, 160));
        cuadro.setMaximumSize(new Dimension(166, 160));
        Color colorBorde = (jugador == null || usada)
                ? new Color(85, 95, 110)
                : colorRareza(jugador.rareza);
        cuadro.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(colorBorde, 2),
                new EmptyBorder(5, 6, 5, 6)));

        JLabel titulo = etiqueta(posicion + "  ·  " + orden, 13, Color.WHITE, true);
        titulo.setHorizontalAlignment(SwingConstants.CENTER);
        cuadro.add(titulo, BorderLayout.NORTH);

        if (jugador == null)
        {
            JLabel vacio = etiqueta("Sin carta", 12, TEXTO_SUAVE, false);
            vacio.setHorizontalAlignment(SwingConstants.CENTER);
            cuadro.add(vacio, BorderLayout.CENTER);
            cuadro.setEnabled(false);
        } else
        {
            JPanel contenido = new JPanel(new BorderLayout(4, 0));
            contenido.setOpaque(false);
            JLabel imagen = new JLabel("", SwingConstants.CENTER);
            imagen.setPreferredSize(new Dimension(108, 108));
            ImageIcon icono = cargarImagenCarta(jugador.rutaImagen, 108, 108);
            imagen.setIcon(icono == null ? crearIconoSilueta(108, 108) : icono);
            contenido.add(imagen, BorderLayout.CENTER);
            contenido.add(crearEstadisticasVerticales(jugador, puedeAtacar,
                    faseDefensa ? atributoRespuesta : ""), BorderLayout.EAST);
            cuadro.add(contenido, BorderLayout.CENTER);
            if (icono == null)
            {
                cargarImagenCartaAsync(jugador.rutaImagen, imagen, 108, 108);
            }

            String nombre = usada ? "USADA · " + jugador.nombre : jugador.nombre;
            JLabel etiquetaNombre = etiqueta(nombre, 11, TEXTO, true);
            etiquetaNombre.setHorizontalAlignment(SwingConstants.CENTER);
            cuadro.add(etiquetaNombre, BorderLayout.SOUTH);
            cuadro.setToolTipText(usada ? "Esta carta ya se utilizo en el duelo"
                    : puedeAtacar ? "Pulsa una estadistica de color para atacar"
                    : puedeDefender ? "Seleccionar carta para defender" : "Espera tu turno");

            if (puedeDefender)
            {
                cuadro.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                cuadro.addActionListener(e -> acciones.defender(jugador.id));
                MouseAdapter activarCuadro = new MouseAdapter()
                {
                    @Override
                    public void mouseClicked(MouseEvent e)
                    {
                        if (e.getButton() == MouseEvent.BUTTON1)
                        {
                            cuadro.doClick();
                        }
                    }
                };
                agregarClickEnHijos(cuadro, activarCuadro);
            } else if (!puedeAtacar)
            {
                cuadro.setEnabled(false);
            }
        }
        return cuadro;
    }

    private void agregarClickEnHijos(Container contenedor, MouseAdapter accion)
    {
        for (Component componente : contenedor.getComponents())
        {
            componente.addMouseListener(accion);
            if (componente instanceof Container)
            {
                agregarClickEnHijos((Container) componente, accion);
            }
        }
    }

    public void mostrarError(String mensaje)
    {
        JOptionPane.showMessageDialog(ventana, mensaje, "EFOOTBALL BITS", JOptionPane.ERROR_MESSAGE);
    }

    public void mostrarMensaje(String mensaje, String titulo)
    {
        JOptionPane.showMessageDialog(ventana, mensaje, titulo, JOptionPane.INFORMATION_MESSAGE);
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
        contenidoPrincipal.add(crearDraft(), "draft");
        contenidoPrincipal.add(crearCatalogo(), "catalogo");
        contenidoPrincipal.add(crearDuelo(), "duelo");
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
        btnDraft.addActionListener(e -> acciones.irDraft());
        btnCatalogo.addActionListener(e -> acciones.cargarCatalogo());
        btnDuelo.addActionListener(e -> acciones.abrirDuelo());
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
        irDraft.addActionListener(e -> acciones.irDraft());
        hero.add(irDraft);

        JPanel centro = new JPanel(new GridLayout(1, 2, 18, 0));
        centro.setOpaque(false);
        JPanel accesos = new JPanel(new GridLayout(1, 1, 0, 14));
        accesos.setOpaque(false);
        accesos.add(crearAcceso("DUELO POR TURNOS",
                "Enfrentate a otro usuario usando pistas parciales y emojis por UDP.",
                "Entrar a Duelo", () -> acciones.abrirDuelo()));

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
        btn.addActionListener(e -> accion.run());
        acceso.add(btn);
        return acceso;
    }

    private JPanel crearDraft()
    {
        JPanel pagina = panel(FONDO);
        pagina.setName("draft");
        pagina.setLayout(new BorderLayout(0, 12));
        pagina.setBorder(new EmptyBorder(18, 24, 18, 24));
        JPanel cabecera = panel(FONDO);
        cabecera.setLayout(new BoxLayout(cabecera, BoxLayout.Y_AXIS));
        cabecera.add(etiqueta("DRAFT · FORMACIÓN 4-3-3", 25, TEXTO, true));
        cabecera.add(Box.createVerticalStrut(6));
        cabecera.add(etiqueta("Pulsa un espacio para elegir un futbolista de esa posición. No puedes repetir cartas.",
                14, TEXTO_SUAVE, false));
        pagina.add(cabecera, BorderLayout.NORTH);

        campoDraft = new CampoFutbol();
        campoDraft.setLayout(new GridLayout(1, 4, 8, 0));
        campoDraft.setPreferredSize(new Dimension(1120, 680));
        JScrollPane scrollCampo = new JScrollPane(campoDraft);
        prepararScroll(scrollCampo);
        scrollCampo.setBorder(BorderFactory.createLineBorder(new Color(52, 95, 61), 1));
        pagina.add(scrollCampo, BorderLayout.CENTER);

        JPanel pie = panel(FONDO);
        pie.setLayout(new BorderLayout(12, 0));
        lblProgresoDraft = etiqueta("0 / 11 espacios completos", 14, AMARILLO, true);
        pie.add(lblProgresoDraft, BorderLayout.WEST);
        btnIrDueloDraft = boton("Ir al duelo", AZUL, Color.WHITE);
        btnIrDueloDraft.setEnabled(false);
        btnIrDueloDraft.addActionListener(e -> acciones.abrirDuelo());
        pie.add(btnIrDueloDraft, BorderLayout.EAST);
        pagina.add(pie, BorderLayout.SOUTH);
        return pagina;
    }

    private JPanel crearColumnaDraft(String titulo,
                                     Map<Integer, PRProyCliente.Futbolista> formacion,
                                     int... ordenes)
    {
        JPanel columna = new JPanel();
        columna.setOpaque(false);
        columna.setLayout(new BoxLayout(columna, BoxLayout.Y_AXIS));
        JLabel encabezado = etiqueta(titulo, 12, TEXTO, true);
        encabezado.setAlignmentX(Component.CENTER_ALIGNMENT);
        columna.add(encabezado);
        columna.add(Box.createVerticalStrut(6));
        columna.add(Box.createVerticalGlue());
        for (int i = 0; i < ordenes.length; i++)
        {
            JPanel espacio = crearEspacioDraft(ordenes[i], formacion);
            espacio.setAlignmentX(Component.CENTER_ALIGNMENT);
            columna.add(espacio);
            if (i < ordenes.length - 1)
            {
                columna.add(Box.createVerticalStrut(5));
            }
        }
        columna.add(Box.createVerticalGlue());
        return columna;
    }

    private JPanel crearEspacioDraft(int orden, Map<Integer, PRProyCliente.Futbolista> formacion)
    {
        String posicion = POSICIONES_FORMACION[orden - 1];
        PRProyCliente.Futbolista jugador = formacion.get(orden);
        JPanel espacio = new JPanel(new BorderLayout(0, 3));
        espacio.setOpaque(jugador != null);
        if (jugador != null)
        {
            espacio.setBackground(PANEL_CLARO);
        }
        espacio.setPreferredSize(new Dimension(166, 160));
        espacio.setMaximumSize(new Dimension(166, 160));
        espacio.setBorder(BorderFactory.createCompoundBorder(
                jugador == null
                        ? BorderFactory.createLineBorder(new Color(235, 244, 238, 150), 1)
                        : BorderFactory.createLineBorder(colorRareza(jugador.rareza), 2),
                new EmptyBorder(5, 6, 5, 6)));
        espacio.setCursor(Cursor.getPredefinedCursor(jugador == null
                ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
        espacio.setToolTipText(jugador == null ? "Elegir una carta para esta posición"
                : "Carta fija: " + jugador.nombre);

        JLabel titulo = etiqueta(posicion + "  ·  " + orden, 13, Color.WHITE, true);
        titulo.setHorizontalAlignment(SwingConstants.CENTER);
        espacio.add(titulo, BorderLayout.NORTH);

        JPanel contenido = new JPanel(new BorderLayout(4, 0));
        contenido.setOpaque(false);
        int anchoImagen = jugador == null ? 142 : 108;
        JLabel imagen = new JLabel("", SwingConstants.CENTER);
        imagen.setPreferredSize(new Dimension(anchoImagen, 108));
        ImageIcon icono = jugador == null ? null : cargarImagenCarta(jugador.rutaImagen, anchoImagen, 108);
        imagen.setIcon(icono == null ? crearIconoSilueta(anchoImagen, 108) : icono);
        contenido.add(imagen, BorderLayout.CENTER);
        if (jugador != null)
        {
            contenido.add(crearEstadisticasVerticales(jugador), BorderLayout.EAST);
        }
        espacio.add(contenido, BorderLayout.CENTER);
        String nombre = jugador == null ? "Seleccionar" : jugador.nombre;
        JLabel texto = etiqueta(nombre, 12, jugador == null ? TEXTO_SUAVE : TEXTO, jugador != null);
        texto.setHorizontalAlignment(SwingConstants.CENTER);
        espacio.add(texto, BorderLayout.SOUTH);

        if (jugador == null)
        {
            MouseAdapter accion = new MouseAdapter()
            {
                @Override
                public void mouseClicked(MouseEvent e)
                {
                    if (e.getButton() == MouseEvent.BUTTON1)
                    {
                        acciones.seleccionarEspacioDraft(orden, posicion);
                    }
                }
            };
            espacio.addMouseListener(accion);
            titulo.addMouseListener(accion);
            contenido.addMouseListener(accion);
            imagen.addMouseListener(accion);
            texto.addMouseListener(accion);
        } else if (icono == null)
        {
            cargarImagenCartaAsync(jugador.rutaImagen, imagen, anchoImagen, 108);
        }
        return espacio;
    }

    private JPanel crearEstadisticasVerticales(PRProyCliente.Futbolista jugador)
    {
        return crearEstadisticasVerticales(jugador, false, "");
    }

    private JPanel crearEstadisticasVerticales(PRProyCliente.Futbolista jugador,
                                                boolean botonesActivos, String atributoVisible)
    {
        if (!botonesActivos && atributoVisible != null && !atributoVisible.trim().isEmpty())
        {
            JPanel bloque;
            if ("ATAQUE".equalsIgnoreCase(atributoVisible.trim()))
            {
                bloque = crearBloqueEstadistica("ATQ", jugador.ataque, COLOR_ATAQUE, 36, 29);
            } else if ("CONTROL".equalsIgnoreCase(atributoVisible.trim()))
            {
                bloque = crearBloqueEstadistica("CTR", jugador.control, COLOR_CONTROL, 36, 29);
            } else if ("DEFENSA".equalsIgnoreCase(atributoVisible.trim()))
            {
                bloque = crearBloqueEstadistica("DEF", jugador.defensa, COLOR_DEFENSA, 36, 29);
            } else
            {
                bloque = null;
            }
            if (bloque != null)
            {
                JPanel estadisticaUnica = new JPanel();
                estadisticaUnica.setLayout(new BoxLayout(estadisticaUnica, BoxLayout.Y_AXIS));
                estadisticaUnica.setOpaque(false);
                estadisticaUnica.setPreferredSize(new Dimension(36, 94));
                bloque.setAlignmentX(Component.CENTER_ALIGNMENT);
                bloque.setMaximumSize(new Dimension(36, 29));
                estadisticaUnica.add(Box.createVerticalGlue());
                estadisticaUnica.add(bloque);
                estadisticaUnica.add(Box.createVerticalGlue());
                return estadisticaUnica;
            }
        }

        JPanel estadisticas = new JPanel(new GridLayout(3, 1, 0, 3));
        estadisticas.setOpaque(false);
        estadisticas.setPreferredSize(new Dimension(36, 94));
        if (botonesActivos)
        {
            estadisticas.add(crearBotonEstadistica(jugador, "ATQ", "ATAQUE", jugador.ataque, COLOR_ATAQUE));
            estadisticas.add(crearBotonEstadistica(jugador, "CTR", "CONTROL", jugador.control, COLOR_CONTROL));
            estadisticas.add(crearBotonEstadistica(jugador, "DEF", "DEFENSA", jugador.defensa, COLOR_DEFENSA));
        } else
        {
            estadisticas.add(crearBloqueEstadistica("ATQ", jugador.ataque, COLOR_ATAQUE, 36, 29));
            estadisticas.add(crearBloqueEstadistica("CTR", jugador.control, COLOR_CONTROL, 36, 29));
            estadisticas.add(crearBloqueEstadistica("DEF", jugador.defensa, COLOR_DEFENSA, 36, 29));
        }
        return estadisticas;
    }

    private JButton crearBotonEstadistica(PRProyCliente.Futbolista jugador, String etiqueta,
                                          String atributo, int valor, Color color)
    {
        JButton boton = new JButton("<html><center><small>" + etiqueta
                + "</small><br><b>" + valor + "</b></center></html>");
        boton.setFont(new Font("Dialog", Font.BOLD, 11));
        boton.setMargin(new java.awt.Insets(0, 0, 0, 0));
        boton.setBackground(color);
        boton.setForeground(Color.WHITE);
        boton.setOpaque(true);
        boton.setContentAreaFilled(true);
        boton.setFocusPainted(false);
        boton.setBorder(BorderFactory.createLineBorder(new Color(255, 255, 255, 95), 1));
        boton.setPreferredSize(new Dimension(36, 29));
        boton.setToolTipText("Usar " + atributo + " (" + valor + ") con " + jugador.nombre);
        boton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        boton.addActionListener(e -> acciones.atacar(jugador.id, atributo));
        return boton;
    }

    private JPanel crearBloqueEstadistica(String nombre, int valor, Color color, int ancho, int alto)
    {
        JPanel bloque = new JPanel(new BorderLayout(0, 0));
        bloque.setOpaque(true);
        bloque.setBackground(color);
        bloque.setPreferredSize(new Dimension(ancho, alto));
        bloque.setBorder(BorderFactory.createLineBorder(new Color(255, 255, 255, 95), 1));
        JLabel titulo = etiqueta(nombre, ancho <= 40 ? 8 : 9, Color.WHITE, true);
        titulo.setHorizontalAlignment(SwingConstants.CENTER);
        JLabel valorEstadistica = etiqueta(String.valueOf(valor), ancho <= 40 ? 13 : 15,
                Color.WHITE, true);
        valorEstadistica.setHorizontalAlignment(SwingConstants.CENTER);
        bloque.add(titulo, BorderLayout.NORTH);
        bloque.add(valorEstadistica, BorderLayout.CENTER);
        bloque.setToolTipText(nombre + ": " + valor);
        return bloque;
    }

    private JPanel crearCatalogo()
    {
        JPanel pagina = panel(FONDO);
        pagina.setName("catalogo");
        pagina.setLayout(new BorderLayout(0, 16));
        pagina.setBorder(new EmptyBorder(24, 30, 24, 30));
        pagina.add(etiqueta("CATÁLOGO DE FUTBOLISTAS", 25, TEXTO, true), BorderLayout.NORTH);
        JPanel rejilla = new JPanel(new GridLayout(0, 4, 14, 14));
        rejilla.setOpaque(false);
        JScrollPane scroll = new JScrollPane(rejilla);
        prepararScroll(scroll);
        pagina.add(scroll, BorderLayout.CENTER);
        pagina.putClientProperty("rejilla", rejilla);
        return pagina;
    }

    private JPanel crearDuelo()
    {
        JPanel pagina = panel(FONDO);
        pagina.setName("duelo");
        pagina.setLayout(new BorderLayout(0, 14));
        pagina.setBorder(new EmptyBorder(20, 28, 20, 28));
        JPanel panelEstado = panel(PANEL);
        panelEstado.setLayout(new BoxLayout(panelEstado, BoxLayout.Y_AXIS));
        panelEstado.setBorder(new EmptyBorder(16, 20, 16, 20));

        JPanel filaTop = panel(PANEL);
        filaTop.setLayout(new BorderLayout());
        lblMarcadorDuelo = etiqueta("DUELO EN LINEA | Sin partida activa", 20, AMARILLO, true);
        filaTop.add(lblMarcadorDuelo, BorderLayout.WEST);
        JPanel botonesSala = panel(PANEL);
        JButton btnBuscarDuelo = boton("Buscar Duelo", VERDE, new Color(10, 20, 15));
        btnBuscarDuelo.addActionListener(e -> acciones.buscarDuelo());
        this.btnBuscarDuelo = btnBuscarDuelo;
        JButton btnSalirDuelo = boton("Salir de sala", ROJO, Color.WHITE);
        btnSalirDuelo.addActionListener(e -> acciones.salirDeSalaDuelo());
        botonesSala.add(btnBuscarDuelo);
        botonesSala.add(btnSalirDuelo);
        filaTop.add(botonesSala, BorderLayout.EAST);

        lblFaseDuelo = etiqueta("Completa tu formación 4-3-3 antes de buscar rival.", 15, TEXTO, true);
        lblPistaRival = etiqueta("Pista del rival: (oculta hasta que el rival ataque)",
                14, new Color(99, 222, 208), true);
        lblUltimoResultado = etiqueta("Ultimo intercambio: -", 13, TEXTO_SUAVE, false);

        panelEstado.add(filaTop);
        panelEstado.add(Box.createVerticalStrut(8));
        panelEstado.add(lblFaseDuelo);
        panelEstado.add(Box.createVerticalStrut(4));
        panelEstado.add(lblPistaRival);
        panelEstado.add(Box.createVerticalStrut(4));
        panelEstado.add(lblUltimoResultado);
        panelEstado.add(Box.createVerticalStrut(4));

        panelCartasDuelo = new CampoFutbol();
        panelCartasDuelo.setLayout(new GridLayout(1, 4, 8, 0));
        panelCartasDuelo.setPreferredSize(new Dimension(1120, 680));
        JScrollPane scrollCartas = new JScrollPane(panelCartasDuelo);
        prepararScroll(scrollCartas);
        scrollCartas.setBorder(BorderFactory.createLineBorder(new Color(52, 95, 61), 1));
        JPanel panelUdp = panel(new Color(14, 24, 42));
        panelUdp.setLayout(new BorderLayout(12, 6));
        panelUdp.setBorder(new EmptyBorder(12, 16, 12, 16));
        lblEmoteUdp.setForeground(AMARILLO);
        lblEmoteUdp.setFont(new Font("Dialog", Font.BOLD, 14));
        panelUdp.add(lblEmoteUdp, BorderLayout.NORTH);
        JPanel botonesEmoji = panel(new Color(14, 24, 42));
        botonesEmoji.setLayout(new FlowLayout(FlowLayout.LEFT, 8, 4));
        String[] emotes = {"BUENA!", "UFF!", "CRACK!", "MURO DEFENSIVO!", "BUEN PARTIDO!"};
        for (String emote : emotes)
        {
            JButton boton = boton(emote, PANEL_CLARO, TEXTO);
            boton.addActionListener(e -> acciones.enviarEmoji(emote));
            botonesEmoji.add(boton);
        }
        panelUdp.add(botonesEmoji, BorderLayout.SOUTH);

        pagina.add(panelEstado, BorderLayout.NORTH);
        pagina.add(scrollCartas, BorderLayout.CENTER);
        pagina.add(panelUdp, BorderLayout.SOUTH);
        return pagina;
    }

    private ImageIcon cargarImagenCarta(String rutaImagen, int ancho, int alto)
    {
        if (rutaImagen == null || rutaImagen.trim().isEmpty())
        {
            return null;
        }
        return cacheImagenes.get(rutaImagen.trim() + "_" + ancho + "x" + alto);
    }

    private void cargarImagenCartaAsync(String rutaImagen, JLabel etiquetaImagen, int ancho, int alto)
    {
        if (rutaImagen == null || rutaImagen.trim().isEmpty())
        {
            return;
        }
        String ruta = rutaImagen.trim();
        String clave = ruta + "_" + ancho + "x" + alto;
        if (cacheImagenes.containsKey(clave))
        {
            ImageIcon icono = cacheImagenes.get(clave);
            if (icono != null)
            {
                etiquetaImagen.setIcon(icono);
                etiquetaImagen.setText("");
            }
            return;
        }

        new SwingWorker<ImageIcon, Void>()
        {
            @Override
            protected ImageIcon doInBackground() throws Exception
            {
                byte[] bytes = acciones.solicitarImagen(ruta);
                if (bytes == null)
                {
                    return null;
                }
                BufferedImage imagen = ImageIO.read(new ByteArrayInputStream(bytes));
                if (imagen == null)
                {
                    return null;
                }
                double escala = Math.min((double) ancho / imagen.getWidth(),
                        (double) alto / imagen.getHeight());
                int anchoFinal = Math.max(1, (int) Math.round(imagen.getWidth() * escala));
                int altoFinal = Math.max(1, (int) Math.round(imagen.getHeight() * escala));
                Image escalada = imagen.getScaledInstance(anchoFinal, altoFinal, Image.SCALE_SMOOTH);
                return new ImageIcon(escalada);
            }

            @Override
            protected void done()
            {
                try
                {
                    ImageIcon icono = get();
                    if (icono != null)
                    {
                        cacheImagenes.put(clave, icono);
                        etiquetaImagen.setIcon(icono);
                        etiquetaImagen.setText("");
                    }
                } catch (Exception e)
                {
                    System.err.println("No se pudo cargar la imagen " + ruta + ": " + e.getMessage());
                }
            }
        }.execute();
    }

    private ImageIcon crearIconoSilueta(int ancho, int alto)
    {
        BufferedImage imagen = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = imagen.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int marcoAncho = Math.min(ancho, Math.max(1, (int) (alto * 0.78)));
        int marcoX = (ancho - marcoAncho) / 2;
        g.setColor(new Color(205, 207, 210));
        g.fillRoundRect(marcoX, 0, marcoAncho - 1, alto - 1, 18, 18);
        g.setColor(new Color(133, 135, 138));
        int cabeza = Math.max(28, Math.min(ancho, alto) / 3);
        int xCabeza = marcoX + (marcoAncho - cabeza) / 2;
        g.fillOval(xCabeza, alto / 8, cabeza, cabeza);
        int hombroAncho = (int) (marcoAncho * 0.72);
        int hombroX = marcoX + (marcoAncho - hombroAncho) / 2;
        int cuerpoY = alto / 2;
        g.fillRoundRect(hombroX, cuerpoY, hombroAncho, alto - cuerpoY + 8, 24, 24);
        g.dispose();
        return new ImageIcon(imagen);
    }

    private JPanel crearCarta(PRProyCliente.Futbolista jugador,
                              String textoAccion, Color colorAccion, Runnable accion)
    {
        return crearCarta(jugador, textoAccion, colorAccion, accion, 115, 115, 320);
    }

    private JPanel crearCartaCatalogo(PRProyCliente.Futbolista jugador)
    {
        return crearCarta(jugador, null, null, null, 155, 175, 390);
    }

    private JPanel crearCarta(PRProyCliente.Futbolista jugador, String textoAccion, Color colorAccion,
                              Runnable accion, int anchoFoto, int altoFoto, int altoCarta)
    {
        Color borde = colorRareza(jugador.rareza);
        JPanel carta = panel(PANEL_CLARO);
        carta.setLayout(new BoxLayout(carta, BoxLayout.Y_AXIS));
        carta.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(borde, 2), new EmptyBorder(10, 12, 10, 12)));
        carta.setPreferredSize(new Dimension(230, altoCarta));
        JPanel encabezadoCarta = panel(PANEL_CLARO);
        encabezadoCarta.setLayout(new BorderLayout());
        encabezadoCarta.add(etiqueta(jugador.valoracion + "  " + jugador.posicion, 16, AMARILLO, true),
                BorderLayout.WEST);
        encabezadoCarta.add(etiqueta(jugador.rareza, 11, borde, true), BorderLayout.EAST);
        encabezadoCarta.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));
        carta.add(encabezadoCarta);
        carta.add(Box.createVerticalStrut(6));

        ImageIcon icono = cargarImagenCarta(jugador.rutaImagen, anchoFoto, altoFoto);
        JLabel lblFoto = new JLabel("", SwingConstants.CENTER);
        lblFoto.setAlignmentX(Component.CENTER_ALIGNMENT);
        lblFoto.setPreferredSize(new Dimension(anchoFoto, altoFoto));
        lblFoto.setMaximumSize(new Dimension(anchoFoto, altoFoto));
        lblFoto.setIcon(icono == null ? crearIconoSilueta(anchoFoto, altoFoto) : icono);
        if (icono == null)
        {
            cargarImagenCartaAsync(jugador.rutaImagen, lblFoto, anchoFoto, altoFoto);
        }
        carta.add(lblFoto);
        carta.add(Box.createVerticalStrut(8));
        JLabel lblNombre = etiqueta(jugador.nombre, 15, TEXTO, true);
        lblNombre.setAlignmentX(Component.CENTER_ALIGNMENT);
        carta.add(lblNombre);
        JLabel lblClub = etiqueta(jugador.equipo + " | " + jugador.nacionalidad, 11, TEXTO_SUAVE, false);
        lblClub.setAlignmentX(Component.CENTER_ALIGNMENT);
        carta.add(lblClub);
        carta.add(Box.createVerticalStrut(8));
        JPanel estadisticas = new JPanel(new GridLayout(1, 3, 5, 0));
        estadisticas.setOpaque(false);
        estadisticas.add(crearBloqueEstadistica("ATQ", jugador.ataque, COLOR_ATAQUE, 60, 36));
        estadisticas.add(crearBloqueEstadistica("CTR", jugador.control, COLOR_CONTROL, 60, 36));
        estadisticas.add(crearBloqueEstadistica("DEF", jugador.defensa, COLOR_DEFENSA, 60, 36));
        estadisticas.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        carta.add(estadisticas);
        carta.add(Box.createVerticalGlue());
        if (textoAccion != null)
        {
            carta.add(Box.createVerticalStrut(8));
            JButton btn = boton(textoAccion, colorAccion != null ? colorAccion : AZUL, Color.WHITE);
            btn.setAlignmentX(Component.CENTER_ALIGNMENT);
            if (accion != null)
            {
                btn.addActionListener(e -> accion.run());
            } else
            {
                btn.setEnabled(false);
            }
            carta.add(btn);
        }
        return carta;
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

    private Color colorRareza(String rareza)
    {
        if ("EPICO".equalsIgnoreCase(rareza))
        {
            return new Color(248, 201, 81);
        }
        if ("DESTACADO".equalsIgnoreCase(rareza))
        {
            return new Color(91, 208, 219);
        }
        return new Color(95, 112, 140);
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

    private void prepararScroll(JScrollPane scroll)
    {
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(FONDO);
        scroll.setBackground(FONDO);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
    }

    private class CampoFutbol extends JPanel
    {
        CampoFutbol()
        {
            setOpaque(true);
        }

        @Override
        protected void paintComponent(Graphics graphics)
        {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            int ancho = getWidth();
            int alto = getHeight();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setPaint(new GradientPaint(0, 0, new Color(8, 74, 40), 0, alto, new Color(12, 105, 52)));
            g.fillRect(0, 0, ancho, alto);
            g.setColor(new Color(230, 255, 235, 75));
            g.setStroke(new BasicStroke(2f));
            g.drawRoundRect(14, 14, Math.max(0, ancho - 29), Math.max(0, alto - 29), 18, 18);
            g.drawLine(ancho / 2, 15, ancho / 2, alto - 15);
            int diametro = Math.min(ancho / 4, alto / 3);
            g.drawOval((ancho - diametro) / 2, (alto - diametro) / 2, diametro, diametro);
            int areaAncho = ancho / 9;
            int areaAlto = alto / 2;
            g.drawRect(14, (alto - areaAlto) / 2, areaAncho, areaAlto);
            g.drawRect(ancho - areaAncho - 14, (alto - areaAlto) / 2, areaAncho, areaAlto);
            g.drawRect(14, (alto - alto / 4) / 2, ancho / 24, alto / 4);
            g.drawRect(ancho - ancho / 24 - 14, (alto - alto / 4) / 2, ancho / 24, alto / 4);
            g.dispose();
        }
    }
}
