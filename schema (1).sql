-- =====================================================================
-- GROUP 06: GOVERNMENT AGENCY SCHOLARSHIP DISBURSEMENT MANAGEMENT SHCEMA
-- =====================================================================

SET SESSION sql_mode = 'STRICT_TRANS_TABLES,ONLY_FULL_GROUP_BY,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';

CREATE DATABASE IF NOT EXISTS G06_scholar;
USE G06_scholar;

CREATE TABLE college (
    collcode VARCHAR(8)   NOT NULL PRIMARY KEY,
    collname VARCHAR(100) NOT NULL CHECK (CHAR_LENGTH(TRIM(collname)) > 0)
) ENGINE=InnoDB;

CREATE TABLE agency (
    agencode VARCHAR(8)   NOT NULL PRIMARY KEY,
    agenname VARCHAR(120) NOT NULL CHECK (CHAR_LENGTH(TRIM(agenname)) > 0)
) ENGINE=InnoDB;

CREATE TABLE levelexplanation (
    level       ENUM('Undergraduate','Graduate','Both') NOT NULL PRIMARY KEY,
    description VARCHAR(120) NOT NULL
) ENGINE=InnoDB;

CREATE TABLE paycycleexplanation (
    paycycle    ENUM('Monthly','Quarterly','PerTerm') NOT NULL PRIMARY KEY,
    description VARCHAR(120) NOT NULL
) ENGINE=InnoDB;

CREATE TABLE docreqexplanation (
    docreq      ENUM('Receipt','Certification','Either') NOT NULL PRIMARY KEY,
    description VARCHAR(120) NOT NULL
) ENGINE=InnoDB;

CREATE TABLE costtypeexplanation (
    costtype    ENUM('Books','Transport','Lodging','Internet','Other') NOT NULL PRIMARY KEY,
    description VARCHAR(120) NOT NULL
) ENGINE=InnoDB;

CREATE TABLE scholar (
    studno   VARCHAR(12)  NOT NULL PRIMARY KEY,
    fullname VARCHAR(100) NOT NULL CHECK (CHAR_LENGTH(TRIM(fullname)) > 0),
    email    VARCHAR(120) NOT NULL CHECK (email LIKE '%_@_%.__%'),
    mobile   VARCHAR(24)  NULL,
    regdate  DATE         NOT NULL,
    collcode VARCHAR(8)   NOT NULL,
    course   VARCHAR(100) NOT NULL CHECK (CHAR_LENGTH(TRIM(course)) > 0),
    revno    INT UNSIGNED NOT NULL DEFAULT 1 CHECK (revno >= 1),
    FOREIGN KEY (collcode) REFERENCES college(collcode)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE program (
    progcode VARCHAR(12)  NOT NULL PRIMARY KEY,
    progname VARCHAR(120) NOT NULL CHECK (CHAR_LENGTH(TRIM(progname)) > 0),
    agencode VARCHAR(8)   NOT NULL,
    level    ENUM('Undergraduate','Graduate','Both') NOT NULL,
    progtype ENUM('FixedAllowance','ExpenseSupport') NOT NULL,
    active   TINYINT UNSIGNED NOT NULL DEFAULT 1 CHECK (active IN (0, 1)),   
    revno    INT UNSIGNED NOT NULL DEFAULT 1 CHECK (revno >= 1),
    UNIQUE (progcode, progtype),
    FOREIGN KEY (agencode) REFERENCES agency (agencode)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    FOREIGN KEY (level) REFERENCES levelexplanation (level)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE fixedallowance (
    progcode VARCHAR(12) NOT NULL,
    progtype ENUM('FixedAllowance','ExpenseSupport') NOT NULL DEFAULT 'FixedAllowance' CHECK (progtype = 'FixedAllowance'),
    baserate DECIMAL(12,2) NOT NULL CHECK (baserate > 0),
    paycycle ENUM('Monthly','Quarterly','PerTerm') NOT NULL,
    PRIMARY KEY (progcode, progtype),
    FOREIGN KEY (progcode, progtype) REFERENCES program (progcode, progtype)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    FOREIGN KEY (paycycle) REFERENCES paycycleexplanation (paycycle)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE expensesupport (
    progcode VARCHAR(12) NOT NULL,
    progtype ENUM('FixedAllowance','ExpenseSupport') NOT NULL DEFAULT 'ExpenseSupport' CHECK (progtype = 'ExpenseSupport'),
    itemcap  DECIMAL(12,2) NOT NULL CHECK (itemcap > 0),
    docreq   ENUM('Receipt','Certification','Either') NOT NULL,
    PRIMARY KEY (progcode, progtype),
    FOREIGN KEY (progcode, progtype) REFERENCES program (progcode, progtype)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    FOREIGN KEY (docreq) REFERENCES docreqexplanation (docreq)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE award (
    awardno  VARCHAR(16)   NOT NULL PRIMARY KEY,
    studno   VARCHAR(12)   NOT NULL,
    progcode VARCHAR(12)   NOT NULL,
    awarddt  DATE          NOT NULL,
    startdt  DATE          NOT NULL,
    enddt    DATE          NOT NULL,
    approved DECIMAL(12,2) NOT NULL CHECK (approved > 0),
    status   ENUM('Active','Completed','Cancelled') NOT NULL DEFAULT 'Active',
    remarks  VARCHAR(255)  NULL,
    revno    INT UNSIGNED  NOT NULL DEFAULT 1 CHECK (revno >= 1),
    UNIQUE (studno, progcode, startdt, enddt),
    FOREIGN KEY (studno) REFERENCES scholar (studno)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    FOREIGN KEY (progcode) REFERENCES program (progcode)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CHECK (startdt <= enddt),
    CHECK (awarddt <= enddt)
) ENGINE=InnoDB;

CREATE TABLE disburse (
    awardno VARCHAR(16)       NOT NULL,
    payseq  SMALLINT UNSIGNED NOT NULL CHECK (payseq > 0),
    paydate DATE              NOT NULL,
    payref  VARCHAR(40)       NOT NULL CHECK (CHAR_LENGTH(TRIM(payref)) > 0),
    amount  DECIMAL(12,2)     NOT NULL CHECK (amount > 0),
    paymode ENUM('Bank','Check','Cash') NOT NULL,
    payee   VARCHAR(120)      NOT NULL CHECK (CHAR_LENGTH(TRIM(payee)) > 0),
    remarks VARCHAR(255)      NULL,
    revno   INT UNSIGNED      NOT NULL DEFAULT 1 CHECK (revno >= 1),
    PRIMARY KEY (awardno, payseq),
    FOREIGN KEY (awardno) REFERENCES award (awardno)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE studycost (
    costno   VARCHAR(16)   NOT NULL PRIMARY KEY,
    awardno  VARCHAR(16)   NOT NULL,
    costdate DATE          NOT NULL,
    costtype ENUM('Books','Transport','Lodging','Internet','Other') NOT NULL,
    costdesc VARCHAR(255)  NOT NULL CHECK (CHAR_LENGTH(TRIM(costdesc)) > 0),
    doctype  ENUM('Receipt','Certification') NOT NULL,
    docref   VARCHAR(40)   NOT NULL CHECK (CHAR_LENGTH(TRIM(docref)) > 0),
    amount   DECIMAL(12,2) NOT NULL CHECK (amount > 0),
    remarks  VARCHAR(255)  NULL,
    revno    INT UNSIGNED  NOT NULL DEFAULT 1 CHECK (revno >= 1),
    FOREIGN KEY (awardno) REFERENCES award (awardno)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    FOREIGN KEY (costtype) REFERENCES costtypeexplanation (costtype)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE levelexplanationdescription (
    level ENUM('Undergraduate','Graduate','Both') PRIMARY KEY,
    description VARCHAR(120) NOT NULL
) ENGINE=InnoDB;

INSERT INTO levelexplanationdescription (level, description)
VALUES
    ('Undergraduate', 'This program is applicable only to undergraduate students'),
    ('Graduate', 'This program is applicable only to graduate students'),
    ('Both', 'This program is applicable to both undergraduate and graduate students');

CREATE TABLE costtypeexplanationdescription (
    costtype ENUM('Books','Transport','Lodging','Internet','Other') PRIMARY KEY,
    description VARCHAR(255) NOT NULL
) ENGINE=InnoDB;

INSERT INTO costtypeexplanationdescription (costtype, description)
VALUES
    ('Books', 'Textbooks, manuals, and required course reading materials'),
    ('Transport', 'Travel between home, campus, and required academic sites'),
    ('Lodging', 'Housing or boarding costs during the coverage period'),
    ('Internet', 'Internet or connectivity used for learning (load, data plans, broadband)'),
    ('Other', 'Study costs that fit no category above; needs a specific description');

CREATE TABLE paycycleexplanationdescription (
    paycycle ENUM('Monthly','Quarterly','PerTerm') PRIMARY KEY,
    description VARCHAR(255) NOT NULL
) ENGINE=InnoDB;

INSERT INTO paycycleexplanationdescription (paycycle, description)
VALUES
    ('Monthly', 'Funds are disbursed every month once'),
    ('Quarterly', 'Funds are disbursed every quarter (once every 3 months)'),
    ('PerTerm', 'Funds are disbursed per term of the institution (not standardized)');

CREATE TABLE docreqexplanationdescription (
    docreq ENUM('Receipt','Certification','Either') PRIMARY KEY,
    description VARCHAR(255) NOT NULL
) ENGINE=InnoDB;

INSERT INTO docreqexplanationdescription (docreq, description)
VALUES
    ('Receipt', 'The supporting proof document must be receipts of what has been purchased'),
    ('Certification', 'The supporting proof document must be certifications'),
    ('Either', 'The supporting proof document can either be receipts of what was purchased or certifications');


CREATE DATABASE IF NOT EXISTS G06_scholar_stage;
USE G06_scholar_stage;

CREATE TABLE scholar (
studno VARCHAR(12) NOT NULL PRIMARY KEY,
fullname VARCHAR(100) NOT NULL,
email VARCHAR(120) NOT NULL,
mobile VARCHAR(24) NULL,
regdate DATE NOT NULL,
collcode VARCHAR(8) NOT NULL,
collname VARCHAR(100) NOT NULL,
course VARCHAR(100) NOT NULL,
revno INT UNSIGNED NOT NULL DEFAULT 1
) ENGINE=InnoDB;

CREATE TABLE program (
progcode VARCHAR(12) NOT NULL PRIMARY KEY,
progname VARCHAR(120) NOT NULL,
agencode VARCHAR(8) NOT NULL,
agenname VARCHAR(120) NOT NULL,
level ENUM('Undergraduate','Graduate','Both') NOT NULL,
progtype ENUM('FixedAllowance','ExpenseSupport') NOT NULL,
baserate DECIMAL(12,2) NULL,
paycycle ENUM('Monthly','Quarterly','PerTerm') NULL,
itemcap DECIMAL(12,2) NULL,
docreq ENUM('Receipt','Certification','Either') NULL,
active TINYINT UNSIGNED NOT NULL DEFAULT 1,
revno INT UNSIGNED NOT NULL DEFAULT 1
) ENGINE=InnoDB;

USE G06_scholar;
