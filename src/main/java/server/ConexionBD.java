package server;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

public class ConexionBD
{

    private static final String URL_PREDETERMINADA = "jdbc:postgresql://localhost:5432/efootball_bits";
    private static final String DRIVER_PREDETERMINADO = "org.postgresql.Driver";
    private static final Properties PROPIEDADES = cargarPropiedades();
    private static final Set<String> POSICIONES_VALIDAS = Set.of("PT", "CT", "MC", "EI", "ED", "DC");

    public static class CartaBD
    {
        public final int idFutbolista;
        public final String nombre;
        public final String nacionalidad;
        public final String equipo;
        public final String liga;
        public final String posicion;
        public final int valoracion;
        public final int ataque;
        public final int control;
        public final int defensa;
        public final String rareza;
        public final String rutaImagen;

        public CartaBD(int idFutbolista, String nombre, String nacionalidad, String equipo,
                       String liga, String posicion, int valoracion, int ataque,
                       int control, int defensa, String rareza, String rutaImagen)
        {
            this.idFutbolista = idFutbolista;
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

    private static String obtenerConfiguracion(String variable, String propiedad, String valorPredeterminado)
    {
        String valor = System.getenv(variable);
        if (valor == null || valor.trim().isEmpty())
        {
            valor = System.getProperty(variable);
        }
        if (valor == null || valor.trim().isEmpty())
        {
            valor = PROPIEDADES.getProperty(propiedad);
        }
        return (valor == null || valor.trim().isEmpty()) ? valorPredeterminado : valor.trim();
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

    public static Connection conectar() throws SQLException
    {
        String url = obtenerConfiguracion("DB_URL", "pr.url", URL_PREDETERMINADA);
        String usuario = obtenerConfiguracion("DB_USER", "pr.user", null);
        String contrasena = obtenerConfiguracion("DB_PASSWORD", "pr.password", null);
        String driver = obtenerConfiguracion("DB_DRIVER", "pr.driver", DRIVER_PREDETERMINADO);

        if (usuario == null || contrasena == null)
        {
            throw new SQLException("Configura DB_USER y DB_PASSWORD o sus valores en config/pr.properties.");
        }

        try {
            Class.forName(driver);
        } catch (ClassNotFoundException e)
        {
            throw new SQLException("No se encontro el controlador JDBC: " + driver, e);
        }

        return DriverManager.getConnection(url, usuario, contrasena);
    }

    //Valida credenciales cifradas con pgcrypto
    public static String validarLogin(String username, String password)
    {
        String sql = "SELECT id_usuario, rol::text AS rol, victorias, derrotas, empates "
                + "FROM usuarios WHERE username = ? AND password_hash = crypt(?, password_hash)";

        try (Connection conn = conectar();
             PreparedStatement ps = conn.prepareStatement(sql))
        {

            ps.setString(1, username);
            ps.setString(2, password);

            try (ResultSet rs = ps.executeQuery())
            {
                if (rs.next())
                {
                    return "OK|" + rs.getInt("id_usuario")
                            + "|" + rs.getString("rol")
                            + "|" + rs.getInt("victorias")
                            + "|" + rs.getInt("derrotas")
                            + "|" + rs.getInt("empates");
                }
            }
            return "ERROR|Usuario o contrasena incorrectos";
        } catch (SQLException e)
        {
            return "ERROR|Fallo en BD al iniciar sesion: " + e.getMessage();
        }
    }

    //Registra un jugador con contraseña cifrada mediante pgcrypto
    public static String registrarUsuario(String username, String password)
    {
        String usuario = username == null ? "" : username.trim();
        String contrasena = password == null ? "" : password.trim();
        if (usuario.isEmpty() || contrasena.isEmpty())
        {
            return "ERROR|El usuario y la contrasena son obligatorios";
        }
        if (usuario.length() > 50 || usuario.contains("|") || contrasena.contains("|"))
        {
            return "ERROR|El usuario o la contrasena no tienen un formato valido";
        }

        String sql = "INSERT INTO usuarios (username, password_hash) "
                + "VALUES (?, crypt(?, gen_salt('bf')))";
        try (Connection conn = conectar();
             PreparedStatement ps = conn.prepareStatement(sql))
        {
            ps.setString(1, usuario);
            ps.setString(2, contrasena);
            if (ps.executeUpdate() == 1)
            {
                return "OK|Usuario registrado correctamente";
            }
            return "ERROR|No se pudo registrar el usuario";
        } catch (SQLException e)
        {
            if ("23505".equalsIgnoreCase(e.getSQLState()))
            {
                return "ERROR|Ese nombre de usuario ya esta registrado";
            }
            return "ERROR|Fallo en BD al registrar usuario: " + e.getMessage();
        }
    }

    public static String consultarPerfil(int idUsuario)
    {
        String sql = "SELECT rol::text AS rol, victorias, derrotas, empates FROM usuarios WHERE id_usuario = ?";
        try (Connection conn = conectar();
             PreparedStatement ps = conn.prepareStatement(sql))
        {
            ps.setInt(1, idUsuario);
            try (ResultSet rs = ps.executeQuery())
            {
                if (rs.next())
                {
                    return "OK|" + rs.getString("rol")
                            + "|" + rs.getInt("victorias")
                            + "|" + rs.getInt("derrotas")
                            + "|" + rs.getInt("empates");
                }
            }
            return "ERROR|Usuario no encontrado";
        } catch (SQLException e)
        {
            return "ERROR|Error al consultar perfil: " + e.getMessage();
        }
    }

    //Consulta el cataogo completo para la posicion solicitada
    public static String sortearDraft(String posicion, Set<Integer> idsExcluidos)
    {
        String pos = posicion.trim().toUpperCase();
        if (!POSICIONES_VALIDAS.contains(pos))
        {
            return "ERROR|Posicion invalida. Usa: PT, CT, MC, EI, ED o DC";
        }

        String sql = "SELECT id_futbolista, nombre, nacionalidad, equipo, liga, "
                + "posicion::text AS posicion, valoracion, ataque, control, defensa, "
                + "rareza::text AS rareza, COALESCE(ruta_imagen, '') AS ruta_imagen "
                + "FROM futbolistas WHERE posicion = CAST(? AS posicion_fut) "
                + "ORDER BY id_futbolista";

        List<CartaBD> epicos = new ArrayList<>();
        List<CartaBD> destacados = new ArrayList<>();
        try (Connection conn = conectar();
             PreparedStatement ps = conn.prepareStatement(sql))
        {

            ps.setString(1, pos);
            try (ResultSet rs = ps.executeQuery())
            {
                while (rs.next())
                {
                    int idFutbolista = rs.getInt("id_futbolista");
                    if (idsExcluidos != null && idsExcluidos.contains(idFutbolista))
                    {
                        continue;
                    }
                    CartaBD carta = crearCartaBD(rs);
                    if ("EPICO".equalsIgnoreCase(carta.rareza.trim()))
                    {
                        epicos.add(carta);
                    } else if ("DESTACADO".equalsIgnoreCase(carta.rareza.trim()))
                    {
                        destacados.add(carta);
                    }
                }
            }

            if (epicos.size() + destacados.size() < 3)
            {
                return "ERROR|No hay 3 futbolistas disponibles para esa posicion";
            }

            List<CartaBD> seleccionadas = new ArrayList<>();
            ThreadLocalRandom azar = ThreadLocalRandom.current();
            while (seleccionadas.size() < 3)
            {
                boolean elegirEpico = azar.nextInt(100) < 30;
                List<CartaBD> grupo;
                if ((elegirEpico && !epicos.isEmpty()) || destacados.isEmpty())
                {
                    grupo = epicos;
                } else
                {
                    grupo = destacados;
                }
                int indice = azar.nextInt(grupo.size());
                seleccionadas.add(grupo.remove(indice));
            }

            StringBuilder lista = new StringBuilder();
            for (CartaBD carta : seleccionadas)
            {
                if (lista.length() > 0)
                {
                    lista.append(";");
                }
                agregarCartaDraft(lista, carta);
            }
            return "OK|" + lista;
        } catch (SQLException e)
        {
            return "ERROR|Error en draft: " + e.getMessage();
        }
    }

    private static void agregarCartaDraft(StringBuilder lista, CartaBD carta)
    {
        lista.append(carta.idFutbolista).append("~")
                .append(carta.nombre).append("~")
                .append(carta.nacionalidad).append("~")
                .append(carta.equipo).append("~")
                .append(carta.liga).append("~")
                .append(carta.posicion).append("~")
                .append(carta.valoracion).append("~")
                .append(carta.ataque).append("~")
                .append(carta.control).append("~")
                .append(carta.defensa).append("~")
                .append(carta.rareza).append("~")
                .append(carta.rutaImagen);
    }

    public static CartaBD obtenerCarta(int idFutbolista)
    {
        String sql = "SELECT id_futbolista, nombre, nacionalidad, equipo, liga, "
                + "posicion::text AS posicion, valoracion, ataque, control, defensa, "
                + "rareza::text AS rareza, COALESCE(ruta_imagen, '') AS ruta_imagen "
                + "FROM futbolistas WHERE id_futbolista = ?";
        try (Connection conn = conectar();
             PreparedStatement ps = conn.prepareStatement(sql))
        {
            ps.setInt(1, idFutbolista);
            try (ResultSet rs = ps.executeQuery())
            {
                return rs.next() ? crearCartaBD(rs) : null;
            }
        } catch (SQLException e)
        {
            System.err.println("Error al obtener futbolista: " + e.getMessage());
            return null;
        }
    }

    public static String consultarFormacion(Map<Integer, Integer> borrador)
    {
        if (borrador == null || borrador.isEmpty())
        {
            return "OK|VACIA";
        }
        String sql = "SELECT id_futbolista, nombre, nacionalidad, equipo, liga, "
                + "posicion::text AS posicion, valoracion, ataque, control, defensa, "
                + "rareza::text AS rareza, COALESCE(ruta_imagen, '') AS ruta_imagen "
                + "FROM futbolistas WHERE id_futbolista = ?";
        StringBuilder lista = new StringBuilder();
        try (Connection conn = conectar();
             PreparedStatement ps = conn.prepareStatement(sql))
        {
            for (int orden = 1; orden <= 11; orden++)
            {
                Integer idFutbolista = borrador.get(orden);
                if (idFutbolista == null)
                {
                    continue;
                }
                ps.setInt(1, idFutbolista);
                try (ResultSet rs = ps.executeQuery())
                {
                    if (rs.next())
                    {
                        if (lista.length() > 0)
                        {
                            lista.append(";");
                        }
                        lista.append(orden).append("~");
                        agregarCarta(lista, rs);
                    }
                }
            }
            return lista.length() == 0 ? "OK|VACIA" : "OK|" + lista;
        } catch (SQLException e)
        {
            return "ERROR|Error al consultar el borrador: " + e.getMessage();
        }
    }

    public static String consultarFutbolistas()
    {
        String sql = "SELECT id_futbolista, nombre, nacionalidad, equipo, liga, "
                + "posicion::text AS posicion, valoracion, ataque, control, defensa, "
                + "rareza::text AS rareza, COALESCE(ruta_imagen, '') AS ruta_imagen "
                + "FROM futbolistas ORDER BY valoracion DESC, nombre";
        StringBuilder lista = new StringBuilder();
        try (Connection conn = conectar();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery())
        {
            while (rs.next())
            {
                if (lista.length() > 0)
                {
                    lista.append(";");
                }
                agregarCarta(lista, rs);
            }
            return "OK|" + lista;
        } catch (SQLException e)
        {
            return "ERROR|Error al consultar futbolistas: " + e.getMessage();
        }
    }

    public static CartaBD obtenerCartaDePartida(int idPartida, int idUsuario, int idFutbolista)
    {
        String sql = "SELECT f.id_futbolista, f.nombre, f.nacionalidad, f.equipo, f.liga, "
                + "f.posicion::text AS posicion, f.valoracion, f.ataque, f.control, f.defensa, "
                + "f.rareza::text AS rareza, COALESCE(f.ruta_imagen, '') AS ruta_imagen "
                + "FROM cartas_partida c JOIN futbolistas f ON c.id_futbolista = f.id_futbolista "
                + "WHERE c.id_partida = ? AND c.id_usuario = ? AND c.id_futbolista = ?";
        try (Connection conn = conectar();
             PreparedStatement ps = conn.prepareStatement(sql))
        {
            ps.setInt(1, idPartida);
            ps.setInt(2, idUsuario);
            ps.setInt(3, idFutbolista);
            try (ResultSet rs = ps.executeQuery())
            {
                return rs.next() ? crearCartaBD(rs) : null;
            }
        } catch (SQLException e)
        {
            System.err.println("Error al consultar carta de partida: " + e.getMessage());
            return null;
        }
    }

    public static int crearPartidaConCartas(int idJ1, int idJ2,
                                            Map<Integer, Integer> borradorJ1,
                                            Map<Integer, Integer> borradorJ2)
    {
        String sqlPartida = "INSERT INTO partidas "
                + "(id_jugador1, id_jugador2, id_ganador, marcador_j1, marcador_j2) "
                + "VALUES (?, ?, NULL, 0, 0) RETURNING id_partida";
        String sqlCarta = "INSERT INTO cartas_partida "
                + "(id_partida, id_usuario, id_futbolista, orden) VALUES (?, ?, ?, ?)";
        try (Connection conn = conectar())
        {
            conn.setAutoCommit(false);
            try {
                int idPartida;
                try (PreparedStatement ps = conn.prepareStatement(sqlPartida))
                {
                    ps.setInt(1, idJ1);
                    ps.setInt(2, idJ2);
                    try (ResultSet rs = ps.executeQuery())
                    {
                        if (!rs.next())
                        {
                            conn.rollback();
                            return -1;
                        }
                        idPartida = rs.getInt("id_partida");
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(sqlCarta))
                {
                    insertarCartasPartida(ps, idPartida, idJ1, borradorJ1);
                    insertarCartasPartida(ps, idPartida, idJ2, borradorJ2);
                    ps.executeBatch();
                }
                conn.commit();
                return idPartida;
            } catch (SQLException e)
            {
                conn.rollback();
                System.err.println("No se pudo guardar el borrador de la partida: " + e.getMessage());
                return -1;
            }
        } catch (SQLException e)
        {
            System.err.println("Error al crear la partida: " + e.getMessage());
            return -1;
        }
    }

    private static void insertarCartasPartida(PreparedStatement ps, int idPartida,int idUsuario, Map<Integer, Integer> borrador)
            throws SQLException
    {
        for (int orden = 1; orden <= 11; orden++)
        {
            Integer idFutbolista = borrador.get(orden);
            if (idFutbolista == null)
            {
                throw new SQLException("El borrador no tiene completo el espacio " + orden);
            }
            ps.setInt(1, idPartida);
            ps.setInt(2, idUsuario);
            ps.setInt(3, idFutbolista);
            ps.setInt(4, orden);
            ps.addBatch();
        }
    }

    public static boolean eliminarPartida(int idPartida)
    {
        try (Connection conn = conectar();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM partidas WHERE id_partida = ?")) {
            ps.setInt(1, idPartida);
            return ps.executeUpdate() > 0;
        } catch (SQLException e)
        {
            System.err.println("Error al eliminar partida cancelada: " + e.getMessage());
            return false;
        }
    }

    private static CartaBD crearCartaBD(ResultSet rs) throws SQLException
    {
        return new CartaBD(rs.getInt("id_futbolista"), rs.getString("nombre"),
                rs.getString("nacionalidad"), rs.getString("equipo"), rs.getString("liga"),
                rs.getString("posicion"), rs.getInt("valoracion"), rs.getInt("ataque"),
                rs.getInt("control"), rs.getInt("defensa"), rs.getString("rareza"),
                rs.getString("ruta_imagen"));
    }

    private static void agregarCarta(StringBuilder lista, ResultSet rs) throws SQLException
    {
        lista.append(rs.getInt("id_futbolista")).append("~")
                .append(rs.getString("nombre")).append("~")
                .append(rs.getString("nacionalidad")).append("~")
                .append(rs.getString("equipo")).append("~")
                .append(rs.getString("liga")).append("~")
                .append(rs.getString("posicion")).append("~")
                .append(rs.getInt("valoracion")).append("~")
                .append(rs.getInt("ataque")).append("~")
                .append(rs.getInt("control")).append("~")
                .append(rs.getInt("defensa")).append("~")
                .append(rs.getString("rareza")).append("~")
                .append(rs.getString("ruta_imagen"));
    }

    //Transaccion SQL: guarda el resultado de la partida existente y actualiza estadisticas
    public static boolean registrarPartida(int idPartida, int idJ1, int idJ2, Integer idGanador,int marcadorJ1, int marcadorJ2)
    {
        String sqlPartida = "UPDATE partidas SET id_ganador = ?, marcador_j1 = ?, marcador_j2 = ? "
                + "WHERE id_partida = ? AND id_jugador1 = ? AND id_jugador2 = ?";
        String sqlVictoria = "UPDATE usuarios SET victorias = victorias + 1 WHERE id_usuario = ?";
        String sqlDerrota = "UPDATE usuarios SET derrotas = derrotas + 1 WHERE id_usuario = ?";
        String sqlEmpate = "UPDATE usuarios SET empates = empates + 1 WHERE id_usuario = ?";

        try (Connection conn = conectar())
        {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(sqlPartida))
                {
                    if (idGanador == null)
                    {
                        ps.setNull(1, Types.INTEGER);
                    } else
                    {
                        ps.setInt(1, idGanador);
                    }
                    ps.setInt(2, marcadorJ1);
                    ps.setInt(3, marcadorJ2);
                    ps.setInt(4, idPartida);
                    ps.setInt(5, idJ1);
                    ps.setInt(6, idJ2);
                    if (ps.executeUpdate() != 1)
                    {
                        throw new SQLException("No se encontro la partida activa para guardar el resultado.");
                    }
                }

                if (idGanador == null)
                {
                    try (PreparedStatement ps = conn.prepareStatement(sqlEmpate))
                    {
                        ps.setInt(1, idJ1);
                        ps.executeUpdate();
                        ps.setInt(1, idJ2);
                        ps.executeUpdate();
                    }
                } else
                {
                    int idPerdedor = (idGanador == idJ1) ? idJ2 : idJ1;
                    try (PreparedStatement psWin = conn.prepareStatement(sqlVictoria);
                         PreparedStatement psLose = conn.prepareStatement(sqlDerrota))
                    {
                        psWin.setInt(1, idGanador);
                        psWin.executeUpdate();
                        psLose.setInt(1, idPerdedor);
                        psLose.executeUpdate();
                    }
                }

                conn.commit();
                return true;
            } catch (SQLException e)
            {
                conn.rollback();
                System.err.println("Transaccion de partida revertida: " + e.getMessage());
                return false;
            }
        } catch (SQLException e)
        {
            System.err.println("Error al registrar partida: " + e.getMessage());
            return false;
        }
    }

    public static String consultarRanking()
    {
        String sql = "SELECT username, victorias, derrotas, empates FROM usuarios "
                + "WHERE rol = 'JUGADOR'::rol_usuario "
                + "ORDER BY victorias DESC, empates DESC, username ASC LIMIT 10";

        StringBuilder lista = new StringBuilder();
        try (Connection conn = conectar();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery())
        {
            while (rs.next())
            {
                if (lista.length() > 0)
                {
                    lista.append(";");
                }
                lista.append(rs.getString("username")).append("~")
                        .append(rs.getInt("victorias")).append("~")
                        .append(rs.getInt("derrotas")).append("~")
                        .append(rs.getInt("empates"));
            }
            return "OK|" + lista;
        } catch (SQLException e)
        {
            return "ERROR|Error al consultar ranking: " + e.getMessage();
        }
    }
}