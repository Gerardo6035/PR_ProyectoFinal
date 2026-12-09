-- Extension para almacenar contraseñas con bcrypt mediante crypt().
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- ENUMS
CREATE TYPE rol_usuario AS ENUM ('ADMIN', 'JUGADOR');
CREATE TYPE rareza_fut AS ENUM ('NORMAL', 'DESTACADO', 'EPICO');
CREATE TYPE posicion_fut AS ENUM ('PT', 'CT', 'MC', 'EI', 'DC', 'ED');

-- TABLA DE USUARIOS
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

-- TABLA DE FUTBOLISTAS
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
    rareza rareza_fut NOT NULL,
    ruta_imagen VARCHAR(255) NOT NULL
);

-- TABLA DE PARTIDAS
CREATE TABLE partidas (
    id_partida SERIAL PRIMARY KEY,
    id_jugador1 INT NOT NULL REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    id_jugador2 INT NOT NULL REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    id_ganador INT REFERENCES usuarios(id_usuario) ON DELETE SET NULL,
    marcador_j1 INT NOT NULL DEFAULT 0 CHECK (marcador_j1 >= 0),
    marcador_j2 INT NOT NULL DEFAULT 0 CHECK (marcador_j2 >= 0),
    fecha_partida TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- TABLA DE CARTAS ASIGNADAS A CADA USUARIO EN UNA PARTIDA
CREATE TABLE cartas_partida (
    id_carta_partida SERIAL PRIMARY KEY,
    id_partida INT NOT NULL REFERENCES partidas(id_partida) ON DELETE CASCADE,
    id_usuario INT NOT NULL REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    id_futbolista INT NOT NULL REFERENCES futbolistas(id_futbolista),
    orden INT NOT NULL CHECK (orden BETWEEN 1 AND 11),
    UNIQUE (id_partida, id_usuario, orden),
    UNIQUE (id_partida, id_usuario, id_futbolista)
);

-- USUARIOS DE PRUEBA
INSERT INTO usuarios (username, password_hash, rol) VALUES
('gerardo', crypt('1234', gen_salt('bf')), 'JUGADOR'),
('jared', crypt('1234', gen_salt('bf')), 'JUGADOR'),
('admin', crypt('admin123', gen_salt('bf')), 'ADMIN');

-- CATALOGO DE FUTBOLISTAS CON SUS RUTAS RELATIVAS DE IMAGEN
-- Las rutas parten de EFOOTBALL_BITS_IMG; no contienen rutas absolutas.
-- No se insertan IDs porque id_futbolista es SERIAL.
INSERT INTO futbolistas
(nombre, nacionalidad, equipo, liga, posicion, valoracion, ataque, control, defensa, rareza, ruta_imagen)
VALUES
-- DEFENSAS CENTRALES - DESTACADOS
('Cristian Romero', 'Argentina', 'Tottenham Hotspur', 'Premier League', 'CT', 90, 47, 65, 88, 'DESTACADO', 'CT/DESTACADOS/CT_DES_cristian-romero-efhub.png'),
('Diego Carlos', 'Brasil', 'Sevilla FC', 'LaLiga', 'CT', 90, 43, 58, 90, 'DESTACADO', 'CT/DESTACADOS/CT_DES_diego-carlos-efhub.png'),
('Fikayo Tomori', 'Inglaterra', 'AC Milan', 'Serie A', 'CT', 90, 48, 64, 89, 'DESTACADO', 'CT/DESTACADOS/CT_DES_fikayo-tomori-efhub.png'),
('Gerard Piqué', 'España', 'FC Barcelona', 'LaLiga', 'CT', 90, 52, 75, 90, 'DESTACADO', 'CT/DESTACADOS/CT_DES_gerard-pique-efhub.png'),
('Giorgio Chiellini', 'Italia', 'Juventus', 'Serie A', 'CT', 90, 40, 66, 92, 'DESTACADO', 'CT/DESTACADOS/CT_DES_giorgio-chiellini-efhub.png'),
('Joel Matip', 'Camerún', 'Liverpool', 'Premier League', 'CT', 90, 45, 65, 88, 'DESTACADO', 'CT/DESTACADOS/CT_DES_joel-matip-efhub.png'),
('John Stones', 'Inglaterra', 'Manchester City', 'Premier League', 'CT', 90, 54, 74, 89, 'DESTACADO', 'CT/DESTACADOS/CT_DES_john-stones-efhub.png'),
('Presnel Kimpembe', 'Francia', 'Paris Saint-Germain', 'Ligue 1', 'CT', 90, 42, 64, 87, 'DESTACADO', 'CT/DESTACADOS/CT_DES_presnel-kimpembe-efhub.png'),
('Ramiro Funes Mori', 'Argentina', 'Cruz Azul', 'Liga MX', 'CT', 90, 42, 60, 85, 'DESTACADO', 'CT/DESTACADOS/CT_DES_ramiro-funes-mori-efhub.png'),
('Unai Bilbao', 'España', 'Atlético de San Luis', 'Liga MX', 'CT', 90, 43, 60, 86, 'DESTACADO', 'CT/DESTACADOS/CT_DES_unai-bilbao-efhub.png'),

-- DEFENSAS CENTRALES - EPICOS
('Carles Puyol', 'España', 'FC Barcelona', 'LaLiga', 'CT', 99, 53, 78, 98, 'EPICO', 'CT/EPICOS/CT_EPIC_carles-puyol-efhub.png'),
('Dayot Upamecano', 'Francia', 'Bayern Munich', 'Bundesliga', 'CT', 99, 54, 70, 94, 'EPICO', 'CT/EPICOS/CT_EPIC_dayot-upamecano-efhub.png'),
('Fabio Cannavaro', 'Italia', 'Real Madrid', 'LaLiga', 'CT', 99, 49, 72, 98, 'EPICO', 'CT/EPICOS/CT_EPIC_fabio-cannavaro-efhub.png'),
('Frank Rijkaard', 'Países Bajos', 'AC Milan', 'Serie A', 'CT', 99, 58, 78, 96, 'EPICO', 'CT/EPICOS/CT_EPIC_frank-rijkaard-efhub.png'),
('Jaap Stam', 'Países Bajos', 'Manchester United', 'Premier League', 'CT', 99, 51, 68, 96, 'EPICO', 'CT/EPICOS/CT_EPIC_jaap-stam-efhub.png'),
('Lilian Thuram', 'Francia', 'FC Barcelona', 'LaLiga', 'CT', 99, 53, 76, 96, 'EPICO', 'CT/EPICOS/CT_EPIC_lilian-thuram-efhub.png'),
('Marcel Desailly', 'Francia', 'AC Milan', 'Serie A', 'CT', 99, 54, 71, 97, 'EPICO', 'CT/EPICOS/CT_EPIC_marcel-desailly-efhub.png'),
('Paolo Maldini', 'Italia', 'AC Milan', 'Serie A', 'CT', 99, 52, 80, 99, 'EPICO', 'CT/EPICOS/CT_EPIC_paolo-maldini-efhub.png'),
('Rafael Márquez', 'México', 'FC Barcelona', 'LaLiga', 'CT', 99, 58, 82, 95, 'EPICO', 'CT/EPICOS/CT_EPIC_rafael-marquez-efhub.png'),
('Raphaël Varane', 'Francia', 'Real Madrid', 'LaLiga', 'CT', 99, 55, 72, 95, 'EPICO', 'CT/EPICOS/CT_EPIC_raphael-varane-efhub.png'),

-- DELANTEROS CENTROS - DESTACADOS
('Alexandre Lacazette', 'Francia', 'Arsenal', 'Premier League', 'DC', 90, 93, 85, 34, 'DESTACADO', 'DC/DESTACADOS/DC_DES_alexandre-lacazette-efhub.png'),
('Javier Hernández', 'México', 'LA Galaxy', 'MLS', 'DC', 90, 93, 82, 28, 'DESTACADO', 'DC/DESTACADOS/DC_DES_chicharito-efhub.png'),
('Darwin Núñez', 'Uruguay', 'Benfica', 'Primeira Liga', 'DC', 90, 95, 82, 30, 'DESTACADO', 'DC/DESTACADOS/DC_DES_darwin-nunez-efhub.png'),
('Edinson Cavani', 'Uruguay', 'Manchester United', 'Premier League', 'DC', 90, 94, 80, 35, 'DESTACADO', 'DC/DESTACADOS/DC_DES_edinson-cavani-efhub.png'),
('Gerard Moreno', 'España', 'Villarreal', 'LaLiga', 'DC', 90, 93, 85, 37, 'DESTACADO', 'DC/DESTACADOS/DC_DES_gerard-moreno-efhub.png'),
('Iago Aspas', 'España', 'Celta de Vigo', 'LaLiga', 'DC', 90, 92, 88, 32, 'DESTACADO', 'DC/DESTACADOS/DC_DES_iago-aspas-efhub.png'),
('Jonathan David', 'Canadá', 'Lille', 'Ligue 1', 'DC', 90, 94, 83, 29, 'DESTACADO', 'DC/DESTACADOS/DC_DES_jonathan-david-efhub.png'),
('Julián Quiñones', 'Colombia', 'Club América', 'Liga MX', 'DC', 90, 95, 81, 37, 'DESTACADO', 'DC/DESTACADOS/DC_DES_julian-quinones-efhub.png'),
('Kevin Volland', 'Alemania', 'Monaco', 'Ligue 1', 'DC', 90, 91, 84, 35, 'DESTACADO', 'DC/DESTACADOS/DC_DES_kevin-volland-efhub.png'),
('Patrik Schick', 'República Checa', 'Bayer Leverkusen', 'Bundesliga', 'DC', 90, 94, 81, 34, 'DESTACADO', 'DC/DESTACADOS/DC_DES_patrik-schick-efhub.png'),

-- DELANTEROS CENTROS - EPICOS
('Cristiano Ronaldo', 'Portugal', 'Real Madrid', 'LaLiga', 'DC', 99, 99, 98, 35, 'EPICO', 'DC/EPICOS/DC_EPIC_cristiano-ronaldo-efhub.png'),
('Diego Forlán', 'Uruguay', 'Atlético de Madrid', 'LaLiga', 'DC', 99, 96, 88, 33, 'EPICO', 'DC/EPICOS/DC_EPIC_diego-forlan-efhub.png'),
('Erling Haaland', 'Noruega', 'Manchester City', 'Premier League', 'DC', 99, 98, 85, 34, 'EPICO', 'DC/EPICOS/DC_EPIC_erling-haaland-efhub.png'),
('Filippo Inzaghi', 'Italia', 'AC Milan', 'Serie A', 'DC', 99, 96, 82, 30, 'EPICO', 'DC/EPICOS/DC_EPIC_filippo-inzaghi-efhub.png'),
('Harry Kane', 'Inglaterra', 'Tottenham Hotspur', 'Premier League', 'DC', 99, 97, 91, 39, 'EPICO', 'DC/EPICOS/DC_EPIC_harry-kane-efhub.png'),
('Karl-Heinz Rummenigge', 'Alemania', 'Bayern Munich', 'Bundesliga', 'DC', 99, 97, 91, 37, 'EPICO', 'DC/EPICOS/DC_EPIC_k.-heinz-rummenigge-efhub.png'),
('Pierre-Emerick Aubameyang', 'Gabón', 'Borussia Dortmund', 'Bundesliga', 'DC', 99, 96, 83, 31, 'EPICO', 'DC/EPICOS/DC_EPIC_p.-e.-aubameyang-efhub.png'),
('Thierry Henry', 'Francia', 'Arsenal', 'Premier League', 'DC', 99, 97, 93, 34, 'EPICO', 'DC/EPICOS/DC_EPIC_thierry-henry-efhub.png'),
('Zlatan Ibrahimović', 'Suecia', 'AC Milan', 'Serie A', 'DC', 99, 97, 94, 39, 'EPICO', 'DC/EPICOS/DC_EPIC_zlatan-ibrahimovic-efhub.png'),

-- EXTREMOS DERECHOS - DESTACADOS
('Adama Traoré', 'España', 'FC Barcelona', 'LaLiga', 'ED', 90, 88, 83, 39, 'DESTACADO', 'ED/DESTACADOS/ED_DES_adama-traore-efhub.png'),
('Ángel Di María', 'Argentina', 'Paris Saint-Germain', 'Ligue 1', 'ED', 90, 90, 92, 40, 'DESTACADO', 'ED/DESTACADOS/ED_DES_angel-di-maria-efhub.png'),
('Dejan Kulusevski', 'Suecia', 'Tottenham Hotspur', 'Premier League', 'ED', 90, 88, 87, 40, 'DESTACADO', 'ED/DESTACADOS/ED_DES_dejan-kulusevski-efhub.png'),
('Federico Chiesa', 'Italia', 'Juventus', 'Serie A', 'ED', 90, 91, 87, 40, 'DESTACADO', 'ED/DESTACADOS/ED_DES_federico-chiesa-efhub.png'),
('Gelson Martins', 'Portugal', 'Monaco', 'Ligue 1', 'ED', 90, 88, 84, 36, 'DESTACADO', 'ED/DESTACADOS/ED_DES_gelson-martins-efhub.png'),
('Rafa Silva', 'Portugal', 'Benfica', 'Primeira Liga', 'ED', 90, 88, 90, 39, 'DESTACADO', 'ED/DESTACADOS/ED_DES_rafa-silva-efhub.png'),
('Riyad Mahrez', 'Argelia', 'Manchester City', 'Premier League', 'ED', 90, 93, 95, 35, 'DESTACADO', 'ED/DESTACADOS/ED_DES_riyad-mahrez-efhub.png'),
('Roberto Alvarado', 'México', 'Guadalajara', 'Liga MX', 'ED', 90, 86, 88, 43, 'DESTACADO', 'ED/DESTACADOS/ED_DES_roberto-alvarado-efhub.png'),
('Rodrygo', 'Brasil', 'Real Madrid', 'LaLiga', 'ED', 90, 93, 89, 35, 'DESTACADO', 'ED/DESTACADOS/ED_DES_rodrygo-efhub.png'),
('Sofiane Feghouli', 'Argelia', 'Galatasaray', 'Süper Lig', 'ED', 90, 85, 84, 43, 'DESTACADO', 'ED/DESTACADOS/ED_DES_sofiane-feghouli-efhub.png'),

-- EXTREMOS DERECHOS - EPICOS
('Bojan Krkić', 'España', 'FC Barcelona', 'LaLiga', 'ED', 99, 92, 94, 37, 'EPICO', 'ED/EPICOS/ED_EPIC_bojan-krkic-efhub.png'),
('Dirk Kuyt', 'Países Bajos', 'Liverpool', 'Premier League', 'ED', 99, 94, 90, 42, 'EPICO', 'ED/EPICOS/ED_EPIC_dirk-kuyt-efhub.png'),
('Franck Ribéry', 'Francia', 'Bayern Munich', 'Bundesliga', 'ED', 99, 97, 97, 34, 'EPICO', 'ED/EPICOS/ED_EPIC_franck-ribery-efhub.png'),
('Gareth Bale', 'Gales', 'Real Madrid', 'LaLiga', 'ED', 99, 98, 91, 38, 'EPICO', 'ED/EPICOS/ED_EPIC_gareth-bale-efhub.png'),
('George Best', 'Irlanda del Norte', 'Manchester United', 'Premier League', 'ED', 99, 95, 97, 40, 'EPICO', 'ED/EPICOS/ED_EPIC_george-best-efhub.png'),
('Lamine Yamal', 'España', 'FC Barcelona', 'LaLiga', 'ED', 99, 97, 96, 32, 'EPICO', 'ED/EPICOS/ED_EPIC_lamine-yamal-efhub.png'),
('Lionel Messi', 'Argentina', 'FC Barcelona', 'LaLiga', 'ED', 99, 99, 99, 40, 'EPICO', 'ED/EPICOS/ED_EPIC_lionel-messi-efhub.png'),
('Luis Figo', 'Portugal', 'Real Madrid', 'LaLiga', 'ED', 99, 96, 95, 42, 'EPICO', 'ED/EPICOS/ED_EPIC_luis-figo-efhub.png'),
('Paulo Sérgio', 'Brasil', 'Bayern Munich', 'Bundesliga', 'ED', 99, 94, 95, 39, 'EPICO', 'ED/EPICOS/ED_EPIC_paulo-sergio-efhub.png'),

-- EXTREMOS IZQUIERDOS - DESTACADOS
('Ansu Fati', 'España', 'FC Barcelona', 'LaLiga', 'EI', 90, 93, 90, 33, 'DESTACADO', 'EI/DESTACADOS/EI_DES_ansu-fati-efhub.png'),
('Christian Pulisic', 'Estados Unidos', 'Chelsea', 'Premier League', 'EI', 90, 93, 91, 35, 'DESTACADO', 'EI/DESTACADOS/EI_DES_christian-pulisic-efhub.png'),
('Dušan Tadić', 'Serbia', 'Ajax', 'Eredivisie', 'EI', 90, 90, 94, 43, 'DESTACADO', 'EI/DESTACADOS/EI_DES_dusan-tadic-efhub.png'),
('Jadon Sancho', 'Inglaterra', 'Manchester United', 'Premier League', 'EI', 90, 91, 93, 34, 'DESTACADO', 'EI/DESTACADOS/EI_DES_jadon-sancho-efhub.png'),
('Leroy Sané', 'Alemania', 'Bayern Munich', 'Bundesliga', 'EI', 90, 95, 91, 33, 'DESTACADO', 'EI/DESTACADOS/EI_DES_leroy-sane-efhub.png'),
('Ousmane Dembélé', 'Francia', 'FC Barcelona', 'LaLiga', 'EI', 90, 94, 93, 31, 'DESTACADO', 'EI/DESTACADOS/EI_DES_ousmane-dembele-efhub.png'),
('Raheem Sterling', 'Inglaterra', 'Manchester City', 'Premier League', 'EI', 90, 95, 91, 30, 'DESTACADO', 'EI/DESTACADOS/EI_DES_raheem-sterling-efhub.png'),
('Richarlison', 'Brasil', 'Everton', 'Premier League', 'EI', 90, 94, 86, 42, 'DESTACADO', 'EI/DESTACADOS/EI_DES_richarlison-efhub.png'),
('Vinícius Júnior', 'Brasil', 'Real Madrid', 'LaLiga', 'EI', 90, 97, 96, 30, 'DESTACADO', 'EI/DESTACADOS/EI_DES_vinicius-junior-efhub.png'),

-- EXTREMOS IZQUIERDOS - EPICOS
('Eden Hazard', 'Bélgica', 'Chelsea', 'Premier League', 'EI', 99, 97, 97, 33, 'EPICO', 'EI/EPICOS/EI_EPIC_eden-hazard-efhub.png'),
('Gabriel Martinelli', 'Brasil', 'Arsenal', 'Premier League', 'EI', 99, 96, 90, 37, 'EPICO', 'EI/EPICOS/EI_EPIC_gabriel-martinelli-efhub.png'),
('Khvicha Kvaratskhelia', 'Georgia', 'Paris Saint-Germain', 'Ligue 1', 'EI', 99, 97, 96, 34, 'EPICO', 'EI/EPICOS/EI_EPIC_k.-kvaratskhelia-efhub.png'),
('Lorenzo Insigne', 'Italia', 'Napoli', 'Serie A', 'EI', 99, 95, 97, 35, 'EPICO', 'EI/EPICOS/EI_EPIC_lorenzo-insigne-efhub.png'),
('Marco Reus', 'Alemania', 'Borussia Dortmund', 'Bundesliga', 'EI', 99, 96, 94, 39, 'EPICO', 'EI/EPICOS/EI_EPIC_marco-reus-efhub.png'),
('Neymar Jr.', 'Brasil', 'FC Barcelona', 'LaLiga', 'EI', 99, 98, 97, 33, 'EPICO', 'EI/EPICOS/EI_EPIC_neymar-jr-efhub.png'),
('Rafael Leão', 'Portugal', 'AC Milan', 'Serie A', 'EI', 99, 97, 91, 33, 'EPICO', 'EI/EPICOS/EI_EPIC_rafael-leao-efhub.png'),
('Ronaldinho Gaúcho', 'Brasil', 'FC Barcelona', 'LaLiga', 'EI', 99, 97, 97, 40, 'EPICO', 'EI/EPICOS/EI_EPIC_ronaldinho-gaucho-efhub.png'),
('Sadio Mané', 'Senegal', 'Liverpool', 'Premier League', 'EI', 99, 96, 90, 42, 'EPICO', 'EI/EPICOS/EI_EPIC_sadio-mane-efhub.png'),

-- MEDIOCAMPISTAS - DESTACADOS
('Dani Parejo', 'España', 'Villarreal', 'LaLiga', 'MC', 90, 81, 94, 75, 'DESTACADO', 'MC/DESTACADOS/MC_DES_dani-parejo-efhub.png'),
('Federico Valverde', 'Uruguay', 'Real Madrid', 'LaLiga', 'MC', 90, 88, 92, 86, 'DESTACADO', 'MC/DESTACADOS/MC_DES_federico-valverde-efhub.png'),
('İlkay Gündoğan', 'Alemania', 'Manchester City', 'Premier League', 'MC', 90, 83, 94, 79, 'DESTACADO', 'MC/DESTACADOS/MC_DES_ilkay-gundogan-efhub.png'),
('Luka Modrić', 'Croacia', 'Real Madrid', 'LaLiga', 'MC', 90, 85, 96, 76, 'DESTACADO', 'MC/DESTACADOS/MC_DES_luka-modric-efhub.png'),
('Marco Verratti', 'Italia', 'Paris Saint-Germain', 'Ligue 1', 'MC', 90, 78, 95, 80, 'DESTACADO', 'MC/DESTACADOS/MC_DES_marco-verratti-efhub.png'),
('Marcos Llorente', 'España', 'Atlético de Madrid', 'LaLiga', 'MC', 90, 86, 91, 83, 'DESTACADO', 'MC/DESTACADOS/MC_DES_marcos-llorente-efhub.png'),
('Pedri', 'España', 'FC Barcelona', 'LaLiga', 'MC', 90, 82, 96, 75, 'DESTACADO', 'MC/DESTACADOS/MC_DES_pedri-efhub.png'),
('Rodrigo De Paul', 'Argentina', 'Atlético de Madrid', 'LaLiga', 'MC', 90, 85, 92, 83, 'DESTACADO', 'MC/DESTACADOS/MC_DES_rodrigo-de-paul-efhub.png'),
('Toni Kroos', 'Alemania', 'Real Madrid', 'LaLiga', 'MC', 90, 88, 97, 76, 'DESTACADO', 'MC/DESTACADOS/MC_DES_toni-kroos-efhub.png'),

-- MEDIOCAMPISTAS - EPICOS
('Andrés Iniesta', 'España', 'FC Barcelona', 'LaLiga', 'MC', 99, 90, 98, 77, 'EPICO', 'MC/EPICOS/MC_EPIC_andres-iniesta-efhub.png'),
('Clarence Seedorf', 'Países Bajos', 'AC Milan', 'Serie A', 'MC', 99, 91, 96, 88, 'EPICO', 'MC/EPICOS/MC_EPIC_clarence-seedorf-efhub.png'),
('David Beckham', 'Inglaterra', 'Real Madrid', 'LaLiga', 'MC', 99, 94, 96, 73, 'EPICO', 'MC/EPICOS/MC_EPIC_david-beckham-efhub.png'),
('Emmanuel Petit', 'Francia', 'Arsenal', 'Premier League', 'MC', 99, 79, 93, 89, 'EPICO', 'MC/EPICOS/MC_EPIC_emmanuel-petit-efhub.png'),
('Frank Lampard', 'Inglaterra', 'Chelsea', 'Premier League', 'MC', 99, 93, 95, 84, 'EPICO', 'MC/EPICOS/MC_EPIC_frank-lampard-efhub.png'),
('Lothar Matthäus', 'Alemania', 'Bayern Munich', 'Bundesliga', 'MC', 99, 90, 96, 92, 'EPICO', 'MC/EPICOS/MC_EPIC_lothar-matthaus-efhub.png'),
('Paul Scholes', 'Inglaterra', 'Manchester United', 'Premier League', 'MC', 99, 91, 97, 80, 'EPICO', 'MC/EPICOS/MC_EPIC_paul-scholes-efhub.png'),
('Steven Gerrard', 'Inglaterra', 'Liverpool', 'Premier League', 'MC', 99, 94, 96, 90, 'EPICO', 'MC/EPICOS/MC_EPIC_steven-gerrard-efhub.png'),
('Xavi Hernández', 'España', 'FC Barcelona', 'LaLiga', 'MC', 99, 91, 98, 79, 'EPICO', 'MC/EPICOS/MC_EPIC_xavi-efhub.png'),

-- PORTEROS - DESTACADOS
('Ederson Moraes', 'Brasil', 'Manchester City', 'Premier League', 'PT', 90, 17, 40, 94, 'DESTACADO', 'PT/DESTACADOS/PT_DES_ederson-moraes-efhub.png'),
('Esteban Andrada', 'Argentina', 'Monterrey', 'Liga MX', 'PT', 90, 13, 28, 89, 'DESTACADO', 'PT/DESTACADOS/PT_DES_esteban-andrada-efhub.png'),
('Guillermo Ochoa', 'México', 'Club América', 'Liga MX', 'PT', 90, 12, 30, 91, 'DESTACADO', 'PT/DESTACADOS/PT_DES_guillermo-ochoa-efhub.png'),
('Jan Oblak', 'Eslovenia', 'Atlético de Madrid', 'LaLiga', 'PT', 90, 10, 34, 96, 'DESTACADO', 'PT/DESTACADOS/PT_DES_jan-oblak-efhub.png'),
('Joan García', 'España', 'FC Barcelona', 'LaLiga', 'PT', 90, 12, 35, 90, 'DESTACADO', 'PT/DESTACADOS/PT_DES_joan-garcia-efhub.png'),
('Thibaut Courtois', 'Bélgica', 'Real Madrid', 'LaLiga', 'PT', 90, 13, 36, 97, 'DESTACADO', 'PT/DESTACADOS/PT_DES_thibaut-courtois-efhub.png'),
('Yann Sommer', 'Suiza', 'Borussia Mönchengladbach', 'Bundesliga', 'PT', 90, 16, 37, 93, 'DESTACADO', 'PT/DESTACADOS/PT_DES_yann-sommer-efhub.png'),
('Camilo Vargas', 'Colombia', 'Atlas', 'Liga MX', 'PT', 90, 14, 32, 92, 'DESTACADO', 'PT/DESTACADOS/PT_DES_camilo-vargas-efhub.png'),

-- PORTEROS - EPICOS
('David Seaman', 'Inglaterra', 'Arsenal', 'Premier League', 'PT', 99, 12, 35, 94, 'EPICO', 'PT/EPICOS/PT_EPIC_david-seaman-efhub.png'),
('Edwin van der Sar', 'Países Bajos', 'Manchester United', 'Premier League', 'PT', 99, 14, 34, 96, 'EPICO', 'PT/EPICOS/PT_EPIC_edwin-van-der-sar-efhub.png'),
('Gianluigi Buffon', 'Italia', 'Juventus', 'Serie A', 'PT', 99, 11, 32, 99, 'EPICO', 'PT/EPICOS/PT_EPIC_gianluigi-buffon-efhub.png'),
('Iker Casillas', 'España', 'Real Madrid', 'LaLiga', 'PT', 99, 13, 37, 97, 'EPICO', 'PT/EPICOS/PT_EPIC_iker-casillas-efhub.png'),
('Manuel Neuer', 'Alemania', 'Bayern Munich', 'Bundesliga', 'PT', 99, 19, 40, 98, 'EPICO', 'PT/EPICOS/PT_EPIC_manuel-neuer-efhub.png'),
('Mike Maignan', 'Francia', 'AC Milan', 'Serie A', 'PT', 99, 16, 36, 96, 'EPICO', 'PT/EPICOS/PT_EPIC_mike-maignan-efhub.png'),
('Oliver Kahn', 'Alemania', 'Bayern Munich', 'Bundesliga', 'PT', 99, 12, 34, 98, 'EPICO', 'PT/EPICOS/PT_EPIC_oliver-kahn-efhub.png'),
('Peter Schmeichel', 'Dinamarca', 'Manchester United', 'Premier League', 'PT', 99, 12, 33, 97, 'EPICO', 'PT/EPICOS/PT_EPIC_peter-schmeichel-efhub.png'),
('Petr Čech', 'República Checa', 'Chelsea', 'Premier League', 'PT', 99, 11, 34, 95, 'EPICO', 'PT/EPICOS/PT_EPIC_petr-cech-efhub.png');