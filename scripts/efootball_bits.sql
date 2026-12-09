-- Base de datos: efootball_bits

CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TYPE rol_usuario AS ENUM ('ADMIN', 'JUGADOR');
CREATE TYPE rareza_fut AS ENUM ('NORMAL', 'DESTACADO', 'EPICO');
CREATE TYPE posicion_fut AS ENUM ('PT', 'CT', 'MC', 'EI', 'DC', 'ED');

CREATE TABLE usuarios (
    id_usuario SERIAL PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    rol rol_usuario NOT NULL DEFAULT 'JUGADOR',
    victorias INT NOT NULL DEFAULT 0 CHECK (victorias >= 0),
    derrotas INT NOT NULL DEFAULT 0 CHECK (derrotas >= 0),
    empates INT NOT NULL DEFAULT 0 CHECK (empates >= 0),
    fecha_registro TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE futbolistas (
    id_futbolista SERIAL PRIMARY KEY,
    nombre VARCHAR(100) NOT NULL,
    nacionalidad VARCHAR(60) NOT NULL,
    equipo VARCHAR(80) NOT NULL,
    liga VARCHAR(80) NOT NULL,
    posicion posicion_fut NOT NULL,
    valoracion INT NOT NULL CHECK (valoracion BETWEEN 1 AND 99),
    ataque INT NOT NULL CHECK (ataque BETWEEN 1 AND 99),
    control INT NOT NULL CHECK (control BETWEEN 1 AND 99),
    defensa INT NOT NULL CHECK (defensa BETWEEN 1 AND 99),
    rareza rareza_fut NOT NULL
);

CREATE TABLE coleccion_usuarios (
    id_carta SERIAL PRIMARY KEY,
    id_usuario INT NOT NULL REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    id_futbolista INT NOT NULL REFERENCES futbolistas(id_futbolista),
    fecha_obtencion TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE partidas (
    id_partida SERIAL PRIMARY KEY,
    id_jugador1 INT NOT NULL REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    id_jugador2 INT NOT NULL REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    id_ganador INT REFERENCES usuarios(id_usuario) ON DELETE SET NULL,
    marcador_j1 INT NOT NULL DEFAULT 0 CHECK (marcador_j1 >= 0),
    marcador_j2 INT NOT NULL DEFAULT 0 CHECK (marcador_j2 >= 0),
    fecha_partida TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Usuarios de prueba
INSERT INTO usuarios (username, password_hash, rol) VALUES
('gerardo', crypt('1234', gen_salt('bf')), 'JUGADOR'),
('jared',   crypt('1234', gen_salt('bf')), 'JUGADOR'),
('admin',   crypt('admin123', gen_salt('bf')), 'ADMIN');

-- 42 FUTBOLISTAS (7 por posicion)
-- PORTEROS (PT - 7)
INSERT INTO futbolistas (nombre, nacionalidad, equipo, liga, posicion, valoracion, ataque, control, defensa, rareza) VALUES
('Gianluigi Buffon', 'Italia', 'Juventus', 'Serie A', 'PT', 96, 35, 74, 97, 'EPICO'),
('Iker Casillas', 'Espana', 'Real Madrid', 'LaLiga', 'PT', 95, 32, 76, 96, 'EPICO'),
('Manuel Neuer', 'Alemania', 'Bayern Munich', 'Bundesliga', 'PT', 93, 45, 85, 94, 'DESTACADO'),
('Thibaut Courtois', 'Belgica', 'Real Madrid', 'LaLiga', 'PT', 92, 34, 73, 94, 'DESTACADO'),
('Alisson Becker', 'Brasil', 'Liverpool', 'Premier League', 'PT', 91, 36, 79, 92, 'DESTACADO'),
('Emiliano Martinez', 'Argentina', 'Aston Villa', 'Premier League', 'PT', 88, 38, 75, 89, 'NORMAL'),
('Mike Maignan', 'Francia', 'AC Milan', 'Serie A', 'PT', 88, 40, 78, 89, 'NORMAL');

-- DEFENSAS CENTRALES (CT - 7)
INSERT INTO futbolistas (nombre, nacionalidad, equipo, liga, posicion, valoracion, ataque, control, defensa, rareza) VALUES
('Paolo Maldini', 'Italia', 'AC Milan', 'Serie A', 'CT', 97, 62, 85, 98, 'EPICO'),
('Carles Puyol', 'Espana', 'FC Barcelona', 'LaLiga', 'CT', 95, 60, 80, 96, 'EPICO'),
('Alessandro Nesta', 'Italia', 'AC Milan', 'Serie A', 'CT', 96, 58, 81, 97, 'EPICO'),
('Virgil van Dijk', 'Paises Bajos', 'Liverpool', 'Premier League', 'CT', 92, 65, 80, 94, 'DESTACADO'),
('William Saliba', 'Francia', 'Arsenal', 'Premier League', 'CT', 91, 61, 81, 93, 'DESTACADO'),
('Antonio Rudiger', 'Alemania', 'Real Madrid', 'LaLiga', 'CT', 89, 63, 76, 90, 'NORMAL'),
('Ronald Araujo', 'Uruguay', 'FC Barcelona', 'LaLiga', 'CT', 88, 64, 77, 89, 'NORMAL');

-- MEDIOCAMPISTAS (MC - 7)
INSERT INTO futbolistas (nombre, nacionalidad, equipo, liga, posicion, valoracion, ataque, control, defensa, rareza) VALUES
('Andres Iniesta', 'Espana', 'FC Barcelona', 'LaLiga', 'MC', 96, 86, 98, 72, 'EPICO'),
('Andrea Pirlo', 'Italia', 'AC Milan', 'Serie A', 'MC', 96, 84, 99, 76, 'EPICO'),
('Xavi Hernandez', 'Espana', 'FC Barcelona', 'LaLiga', 'MC', 95, 82, 99, 75, 'EPICO'),
('Jude Bellingham', 'Inglaterra', 'Real Madrid', 'LaLiga', 'MC', 92, 88, 91, 81, 'DESTACADO'),
('Federico Valverde', 'Uruguay', 'Real Madrid', 'LaLiga', 'MC', 90, 84, 88, 85, 'DESTACADO'),
('Pedri', 'Espana', 'FC Barcelona', 'LaLiga', 'MC', 89, 80, 93, 74, 'NORMAL'),
('Frenkie de Jong', 'Paises Bajos', 'FC Barcelona', 'LaLiga', 'MC', 88, 78, 91, 80, 'NORMAL');

-- EXTREMOS IZQUIERDOS (EI - 7)
INSERT INTO futbolistas (nombre, nacionalidad, equipo, liga, posicion, valoracion, ataque, control, defensa, rareza) VALUES
('Ronaldinho', 'Brasil', 'FC Barcelona', 'LaLiga', 'EI', 98, 95, 99, 48, 'EPICO'),
('Franck Ribery', 'Francia', 'Bayern Munich', 'Bundesliga', 'EI', 96, 93, 96, 52, 'EPICO'),
('Neymar Jr', 'Brasil', 'FC Barcelona', 'LaLiga', 'EI', 94, 92, 96, 45, 'DESTACADO'),
('Vinicius Jr', 'Brasil', 'Real Madrid', 'LaLiga', 'EI', 93, 94, 92, 46, 'DESTACADO'),
('Rafael Leao', 'Portugal', 'AC Milan', 'Serie A', 'EI', 90, 91, 89, 44, 'DESTACADO'),
('Nico Williams', 'Espana', 'Athletic Club', 'LaLiga', 'EI', 87, 88, 87, 47, 'NORMAL'),
('Gabriel Martinelli', 'Brasil', 'Arsenal', 'Premier League', 'EI', 87, 87, 86, 52, 'NORMAL');

-- EXTREMOS DERECHOS (ED - 7)
INSERT INTO futbolistas (nombre, nacionalidad, equipo, liga, posicion, valoracion, ataque, control, defensa, rareza) VALUES
('Lionel Messi', 'Argentina', 'FC Barcelona', 'LaLiga', 'ED', 99, 98, 99, 46, 'EPICO'),
('Luis Figo', 'Portugal', 'Real Madrid', 'LaLiga', 'ED', 95, 91, 96, 54, 'EPICO'),
('Mohamed Salah', 'Egipto', 'Liverpool', 'Premier League', 'ED', 93, 94, 90, 52, 'DESTACADO'),
('Lamine Yamal', 'Espana', 'FC Barcelona', 'LaLiga', 'ED', 91, 89, 93, 48, 'DESTACADO'),
('Bukayo Saka', 'Inglaterra', 'Arsenal', 'Premier League', 'ED', 90, 89, 90, 55, 'DESTACADO'),
('Rodrygo', 'Brasil', 'Real Madrid', 'LaLiga', 'ED', 88, 89, 88, 49, 'NORMAL'),
('Takefusa Kubo', 'Japon', 'Real Sociedad', 'LaLiga', 'ED', 86, 85, 89, 50, 'NORMAL');

-- DELANTEROS CENTROS (DC - 7)
INSERT INTO futbolistas (nombre, nacionalidad, equipo, liga, posicion, valoracion, ataque, control, defensa, rareza) VALUES
('Marco van Basten', 'Paises Bajos', 'AC Milan', 'Serie A', 'DC', 97, 98, 90, 44, 'EPICO'),
('Samuel Etoo', 'Camerun', 'FC Barcelona', 'LaLiga', 'DC', 97, 98, 89, 48, 'EPICO'),
('Kylian Mbappe', 'Francia', 'Real Madrid', 'LaLiga', 'DC', 94, 96, 91, 44, 'DESTACADO'),
('Erling Haaland', 'Noruega', 'Manchester City', 'Premier League', 'DC', 93, 96, 82, 52, 'DESTACADO'),
('Cristiano Ronaldo', 'Portugal', 'Al-Nassr', 'Saudi Pro League', 'DC', 92, 95, 86, 45, 'DESTACADO'),
('Lautaro Martinez', 'Argentina', 'Inter', 'Serie A', 'DC', 89, 90, 84, 54, 'NORMAL'),
('Santiago Gimenez', 'Mexico', 'AC Milan', 'Serie A', 'DC', 84, 86, 79, 46, 'NORMAL');