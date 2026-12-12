package ec.edu.bellini.sagab.modules.identity.entity;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import jakarta.persistence.*;
import lombok.Getter;

@Entity
@Table(name = "rol")
@Getter
public class Rol {
    @Id
    @JdbcTypeCode(SqlTypes.BIGINT) // BIGINT IDENTITY en la base (V48)
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_rol")
    private Short id;

    @Column(nullable = false, unique = true, length = 30)
    private String codigo;   // ADMIN, DOCENTE, REPRESENTANTE, AUDITOR, DECE

    @Column(nullable = false, length = 60)
    private String nombre;
}
