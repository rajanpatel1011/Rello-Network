CREATE TABLE IF NOT EXISTS branch (
    b_Id INTEGER AUTO_INCREMENT PRIMARY KEY,
    Branch_Name VARCHAR(50) NOT NULL DEFAULT ''
);

CREATE TABLE IF NOT EXISTS passout_year (
    p_Id INTEGER AUTO_INCREMENT PRIMARY KEY,
    Passout_yr VARCHAR(50)
);

CREATE TABLE IF NOT EXISTS admin_accounts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL
);

CREATE TABLE IF NOT EXISTS members (
    m_Id INTEGER AUTO_INCREMENT PRIMARY KEY,
    u_Id VARCHAR(50),
    pwd VARCHAR(50),
    f_name VARCHAR(50),
    m_name VARCHAR(50),
    l_name VARCHAR(50),
    dob TIMESTAMP,
    email_Id VARCHAR(50),
    enr_No VARCHAR(50),
    Mob_No VARCHAR(15),
    gender CHAR(1),
    acc_type INTEGER,
    hobbies VARCHAR(100),
    profile_pic VARCHAR(50),
    b_Id INTEGER,
    p_Id INTEGER,
    highest_degree VARCHAR(45),
    first_login INTEGER,
    add1 VARCHAR(45),
    add2 VARCHAR(45),
    tot_exp_month VARCHAR(45),
    tot_exp_year VARCHAR(45),
    keyskills VARCHAR(100),
    mod_Id INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS permision (
    perm_Id INTEGER AUTO_INCREMENT PRIMARY KEY,
    perm_Name VARCHAR(50)
);

CREATE TABLE IF NOT EXISTS album (
    a_Id INTEGER AUTO_INCREMENT PRIMARY KEY,
    uplodr_Id INTEGER,
    perm_Id INTEGER NOT NULL DEFAULT 0,
    date_time TIMESTAMP,
    caption VARCHAR(200),
    upload_pic VARCHAR(50),
    albm_name VARCHAR(45) NOT NULL DEFAULT '',
    creator_Id INTEGER NOT NULL DEFAULT 0,
    albm_pic VARCHAR(45) NOT NULL DEFAULT '',
    details VARCHAR(45) NOT NULL DEFAULT '',
    creation_dttime TIMESTAMP,
    taken_dttime TIMESTAMP,
    delete_flag VARCHAR(45)
);

CREATE TABLE IF NOT EXISTS photos (
    ph_Id INTEGER AUTO_INCREMENT PRIMARY KEY,
    a_Id INTEGER NOT NULL DEFAULT 0,
    ph_title VARCHAR(45) NOT NULL DEFAULT '',
    picture_loc VARCHAR(45) NOT NULL DEFAULT '',
    creator_Id INTEGER NOT NULL DEFAULT 0,
    catption VARCHAR(45) NOT NULL DEFAULT '',
    perm_Id INTEGER NOT NULL DEFAULT 0,
    creation_dttime TIMESTAMP,
    taken_dttime TIMESTAMP
);

CREATE TABLE IF NOT EXISTS forum (
    f_Id INTEGER AUTO_INCREMENT PRIMARY KEY,
    p_sub VARCHAR(50),
    perm_Id INTEGER,
    creator_Id INTEGER,
    date_time TIMESTAMP,
    reciver_Id INTEGER,
    No_Of_cmt INTEGER,
    desription VARCHAR(100) NOT NULL DEFAULT '',
    pinned_flag INTEGER NOT NULL DEFAULT 0,
    delete_flag INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS comment (
    c_Id INTEGER AUTO_INCREMENT PRIMARY KEY,
    f_Id INTEGER NOT NULL DEFAULT 0,
    cmt_data VARCHAR(500),
    m_Id INTEGER,
    date_time TIMESTAMP,
    rate VARCHAR(45)
);

CREATE TABLE IF NOT EXISTS pinned_forum (
    Pinned_Id INTEGER PRIMARY KEY,
    m_Id INTEGER,
    f_Id INTEGER
);

CREATE TABLE IF NOT EXISTS ratecmt (
    cmt_Id INTEGER PRIMARY KEY,
    m_Id INTEGER
);

CREATE TABLE IF NOT EXISTS degree_type (
    d_Id INTEGER AUTO_INCREMENT PRIMARY KEY,
    degree_Type VARCHAR(50)
);

CREATE TABLE IF NOT EXISTS edu_details (
    e_Id INTEGER AUTO_INCREMENT PRIMARY KEY,
    m_Id INTEGER,
    d_Id INTEGER,
    cource_name VARCHAR(50),
    year VARCHAR(50),
    college_name VARCHAR(50)
);

CREATE TABLE IF NOT EXISTS hobbies (
    hob_id INTEGER AUTO_INCREMENT PRIMARY KEY,
    hob_name VARCHAR(45) NOT NULL DEFAULT ''
);

CREATE TABLE IF NOT EXISTS member_hob (
    mh_id INTEGER AUTO_INCREMENT PRIMARY KEY,
    m_id INTEGER NOT NULL DEFAULT 0,
    hob_id INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS proff_details (
    pr_Id INTEGER AUTO_INCREMENT PRIMARY KEY,
    m_Id INTEGER,
    designation VARCHAR(50),
    fun_Area VARCHAR(50),
    start_month VARCHAR(45) NOT NULL DEFAULT '',
    start_year VARCHAR(45) NOT NULL DEFAULT '',
    end_month VARCHAR(45) NOT NULL DEFAULT '',
    end_year VARCHAR(45) NOT NULL DEFAULT '',
    industry_name VARCHAR(45) NOT NULL DEFAULT ''
);

CREATE TABLE IF NOT EXISTS doc_req (
    doc_Id INTEGER AUTO_INCREMENT PRIMARY KEY,
    m_Id INTEGER,
    data VARCHAR(500),
    date_time TIMESTAMP,
    email_Id VARCHAR(50),
    sub VARCHAR(50),
    accept VARCHAR(5),
    pannding VARCHAR(5),
    ready VARCHAR(5),
    rejected VARCHAR(5)
);

CREATE TABLE IF NOT EXISTS init_users (
    i_Id INTEGER AUTO_INCREMENT PRIMARY KEY,
    m_Id INTEGER,
    pwd VARCHAR(50)
);

CREATE TABLE IF NOT EXISTS news (
    n_Id INTEGER AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(50),
    description VARCHAR(200),
    hide VARCHAR(50),
    date_time TIMESTAMP
);

CREATE TABLE IF NOT EXISTS helpsuppot (
    h_Id INTEGER AUTO_INCREMENT PRIMARY KEY,
    email_Id VARCHAR(50),
    msg VARCHAR(500)
);
