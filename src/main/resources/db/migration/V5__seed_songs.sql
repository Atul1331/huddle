-- Artist and album names are made up
INSERT INTO songs (id, title, artist, album, duration_seconds, audio_key)
VALUES
    (gen_random_uuid(), 'Alex Morgan',         'Riya Sen',     'Night Drive',  220, 'songs/Alex morgan.mp3'),
    (gen_random_uuid(), 'Apalon Beats',        'Neon Harbor',  'Night Drive',  148, 'songs/Apalon beats.mp3'),
    (gen_random_uuid(), 'Bolywood Song',      'Kabir Anand',  'Monsoon Tales', 124, 'songs/Bolywood Song.mp3'),
    (gen_random_uuid(), 'Clair Hindi',         'Meera Joshi',  'Monsoon Tales', 220, 'songs/Clair hindi.mp3'),
    (gen_random_uuid(), 'Echoes of Lumen',     'Lumen Field',  'Afterglow',    208, 'songs/Echoes of lumen.mp3'),
    (gen_random_uuid(), 'Kulakovka Bolywood', 'Arjun Rao',    'Street Lights', 109, 'songs/Kulakovka Bolywood.mp3'),
    (gen_random_uuid(), 'Monda',               'Tara Quinn',   'Afterglow',     96, 'songs/Monda.mp3'),
    (gen_random_uuid(), 'Morgen',              'Felix Brandt', 'Afterglow',    220, 'songs/Morgen.mp3'),
    (gen_random_uuid(), 'Sub Clair Indian',    'Dev Malhotra', 'Street Lights', 121, 'songs/Sub Clair Indian.mp3');