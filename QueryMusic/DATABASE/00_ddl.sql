-- 00_ddl.sql | Esquemas y tablas del sistema (QueryMusic)

-- ESQUEMAS: Separan usuarios, catálogo musical y facturación
CREATE SCHEMA IF NOT EXISTS usuarios;
CREATE SCHEMA IF NOT EXISTS musica;
CREATE SCHEMA IF NOT EXISTS facturacion;

-- TABLA 1: Cuentas de usuario y credenciales de acceso
CREATE TABLE IF NOT EXISTS usuarios.usuario (
    id_usuario     SERIAL,
    username       varchar(50) NOT NULL,
    email          varchar(100) NOT NULL,
    password       varchar(255) NOT NULL,
    fecha_registro timestamp without time zone DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT usuario_pkey PRIMARY KEY (id_usuario),
    CONSTRAINT uq_usuario_username UNIQUE (username),
    CONSTRAINT uq_usuario_email UNIQUE (email)
);

-- TABLA 2: Catálogo único de artistas musicales
CREATE TABLE IF NOT EXISTS musica.artista (
    id_artista     SERIAL,
    nombre_artista varchar(100) NOT NULL,

    CONSTRAINT artista_pkey PRIMARY KEY (id_artista),
    CONSTRAINT uq_artista_nombre UNIQUE (nombre_artista)
);

-- TABLA 3: Catálogo único de géneros musicales
CREATE TABLE IF NOT EXISTS musica.genero (
    id_genero     SERIAL,
    nombre_genero varchar(50) NOT NULL,

    CONSTRAINT genero_pkey PRIMARY KEY (id_genero),
    CONSTRAINT uq_genero_nombre UNIQUE (nombre_genero)
);

-- TABLA 4: Catálogo de estados de pago para suscripciones
CREATE TABLE IF NOT EXISTS facturacion.catalogo_pago (
    id_estado_pago SERIAL,
    estado_pago    varchar(30) NOT NULL,

    CONSTRAINT catalogo_pago_pkey PRIMARY KEY (id_estado_pago)
);

-- TABLA 5: Álbumes musicales vinculados a un artista
CREATE TABLE IF NOT EXISTS musica.album (
    id_album         SERIAL,
    nombre_album     varchar(150) NOT NULL,
    anio_lanzamiento integer NOT NULL,
    url_portada      text,
    id_artista       integer NOT NULL,

    CONSTRAINT album_pkey PRIMARY KEY (id_album),
    CONSTRAINT fk_album_artista FOREIGN KEY (id_artista)
        REFERENCES musica.artista (id_artista)
);

-- TABLA 6: Listas de reproducción propias de cada usuario
CREATE TABLE IF NOT EXISTS usuarios.playlist (
    id_playlist    SERIAL,
    nombre_lista   varchar(100) NOT NULL,
    fecha_creacion timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    id_usuario     integer NOT NULL,

    CONSTRAINT playlist_pkey PRIMARY KEY (id_playlist),
    CONSTRAINT fk_playlist_usuario FOREIGN KEY (id_usuario)
        REFERENCES usuarios.usuario (id_usuario)
);

-- TABLA 7: Suscripciones y cobros asociados a usuarios y estados de pago
CREATE TABLE IF NOT EXISTS facturacion.suscripcion (
    id_suscripcion SERIAL,
    monto          numeric(10, 2) NOT NULL,
    fecha_inicio   timestamp without time zone NOT NULL,
    fecha_pago     timestamp without time zone NOT NULL,
    fecha_fin      timestamp without time zone NOT NULL,
    id_estado_pago integer NOT NULL,
    id_usuario     integer NOT NULL,
    descripcion    text NOT NULL,

    CONSTRAINT suscripcion_pkey PRIMARY KEY (id_suscripcion),
    CONSTRAINT fk_pago_usuario FOREIGN KEY (id_usuario)
        REFERENCES usuarios.usuario (id_usuario),
    CONSTRAINT fk_pago_estado FOREIGN KEY (id_estado_pago)
        REFERENCES facturacion.catalogo_pago (id_estado_pago)
);

-- TABLA 8: Canciones del repertorio vinculadas a su álbum y género
CREATE TABLE IF NOT EXISTS musica.cancion (
    id_cancion        SERIAL,
    nombre_cancion    varchar(150) NOT NULL,
    duracion_segundos integer NOT NULL,
    url_archivo       text,
    id_album          integer NOT NULL,
    id_genero         integer NOT NULL,

    CONSTRAINT cancion_pkey PRIMARY KEY (id_cancion),
    CONSTRAINT fk_cancion_album FOREIGN KEY (id_album)
        REFERENCES musica.album (id_album),
    CONSTRAINT cancion_id_genero_fkey FOREIGN KEY (id_genero)
        REFERENCES musica.genero (id_genero)
);

-- TABLA 9: Relación N:M entre playlists y canciones con orden de reproducción
CREATE TABLE IF NOT EXISTS usuarios.playlist_cancion (
    id_playlist        integer NOT NULL,
    id_cancion         integer NOT NULL,
    orden_reproduccion integer NOT NULL,

    CONSTRAINT playlist_cancion_pkey PRIMARY KEY (id_playlist, id_cancion),
    CONSTRAINT fk_pc_playlist FOREIGN KEY (id_playlist)
        REFERENCES usuarios.playlist (id_playlist),
    CONSTRAINT fk_pc_cancion FOREIGN KEY (id_cancion)
        REFERENCES musica.cancion (id_cancion)
);

-- TABLA 10: Historial de reproducciones y marcas de "Me gusta" por usuario
CREATE TABLE IF NOT EXISTS usuarios.usuario_cancion (
    id_usuario_cancion SERIAL,
    id_usuario         integer NOT NULL,
    id_cancion         integer NOT NULL,
    fecha_hora         timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    me_gusta           smallint NOT NULL DEFAULT 0,

    CONSTRAINT usuario_cancion_pkey PRIMARY KEY (id_usuario_cancion),
    CONSTRAINT fk_usuario_cancion_usuario FOREIGN KEY (id_usuario)
        REFERENCES usuarios.usuario (id_usuario),
    CONSTRAINT fk_usuario_cancion_cancion FOREIGN KEY (id_cancion)
        REFERENCES musica.cancion (id_cancion),
    CONSTRAINT chk_usuario_cancion_me_gusta CHECK (me_gusta IN (0, 1))
);
