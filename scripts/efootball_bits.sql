-- Base de datos: efootball_bits

CREATE TABLE usuarios(
    id_usuario SERIAL PRIMARY KEY,
    username VARCHAR(50) UNIQUE NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    monedas INT NOT NULL DEFAULT 1000 CHECK (monedas >= 0),
    rol VARCHAR(20) NOT NULL DEFAULT 'JUGADOR',
    fecha_registro TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE futbolistas(
    id_futbolista SERIAL PRIMARY KEY,
    nombre VARCHAR(100) NOT NULL,
    nacionalidad VARCHAR(60) NOT NULL,
    equipo VARCHAR(80) NOT NULL,
    liga VARCHAR(80) NOT NULL,
    posicion VARCHAR(15) NOT NULL,
    valoracion INT NOT NULL CHECK (valoracion BETWEEN 1 AND 99),
    rareza VARCHAR(20) NOT NULL CHECK (rareza IN ('NORMAL', 'DESTACADO', 'EPICO'))
);

CREATE TABLE coleccion_usuarios (
    id_carta SERIAL PRIMARY KEY,
    id_usuario INT NOT NULL REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    id_futbolista INT NOT NULL REFERENCES futbolistas(id_futbolista),
    fecha_obtencion TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE historial_aperturas (
    id_apertura SERIAL PRIMARY KEY,
    id_usuario INT NOT NULL REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    tipo_sobre INT NOT NULL CHECK (tipo_sobre IN (1, 10)),
    costo_monedas INT NOT NULL,
    fecha_apertura TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Usuarios de prueba
INSERT INTO usuarios (username, password_hash, monedas, rol) VALUES
('gerardo', '1234', 2000, 'JUGADOR'),
('jared', '1234', 2000, 'JUGADOR'),
('admin', 'admin123', 9999, 'ADMIN');

-- Catalogo inicial de 20 futbolistas (6 EPICO, 8 DESTACADO, 6 NORMAL)
INSERT INTO futbolistas (nombre, nacionalidad, equipo, liga, posicion, valoracion, rareza) VALUES
-- EPICOS (Multicast)
('Lionel Messi', 'Argentina', 'FC Barcelona', 'LaLiga', 'ED', 99, 'EPICO'),
('Cristiano Ronaldo', 'Portugal', 'Real Madrid', 'LaLiga', 'DC', 99, 'EPICO'),
('Ronaldinho', 'Brasil', 'FC Barcelona', 'LaLiga', 'EI', 98, 'EPICO'),
('Ronaldo Nazario', 'Brasil', 'Real Madrid', 'LaLiga', 'DC', 98, 'EPICO'),
('Zinedine Zidane', 'Francia', 'Real Madrid', 'LaLiga', 'MO', 97, 'EPICO'),
('Paolo Maldini', 'Italia', 'AC Milan', 'Serie A', 'DFC', 97, 'EPICO'),

-- DESTACADOS
('Thierry Henry', 'Francia', 'Arsenal', 'Premier League', 'DC', 94, 'DESTACADO'),
('Kaka', 'Brasil', 'AC Milan', 'Serie A', 'MO', 94, 'DESTACADO'),
('Neymar Jr', 'Brasil', 'FC Barcelona', 'LaLiga', 'EI', 93, 'DESTACADO'),
('Kylian Mbappe', 'Francia', 'Real Madrid', 'LaLiga', 'DC', 93, 'DESTACADO'),
('Erling Haaland', 'Noruega', 'Manchester City', 'Premier League', 'DC', 93, 'DESTACADO'),
('Jude Bellingham', 'Inglaterra', 'Real Madrid', 'LaLiga', 'MC', 91, 'DESTACADO'),
('Vinicius Jr', 'Brasil', 'Real Madrid', 'LaLiga', 'EI', 91, 'DESTACADO'),
('Lamine Yamal', 'Espana', 'FC Barcelona', 'LaLiga', 'ED', 90, 'DESTACADO'),

-- NORMALES
('Iker Casillas', 'Espana', 'Real Madrid', 'LaLiga', 'PT', 89, 'NORMAL'),
('Hugo Sanchez', 'Mexico', 'Real Madrid', 'LaLiga', 'DC', 89, 'NORMAL'),
('Rafael Marquez', 'Mexico', 'FC Barcelona', 'LaLiga', 'DFC', 88, 'NORMAL'),
('Federico Valverde', 'Uruguay', 'Real Madrid', 'LaLiga', 'MC', 87, 'NORMAL'),
('Pedri', 'Espana', 'FC Barcelona', 'LaLiga', 'MC', 87, 'NORMAL'),
('Santiago Gimenez', 'Mexico', 'AC Milan', 'Serie A', 'DC', 82, 'NORMAL');