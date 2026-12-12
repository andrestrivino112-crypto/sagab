package ec.edu.bellini.sagab.modules.students.entity;

import ec.edu.bellini.sagab.modules.identity.entity.Usuario;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "representante")
@Getter @Setter
public class Representante {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_representante")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario")
    private Usuario usuario;

    @Column(nullable = false, length = 30)
    private String parentesco;

    @Column(length = 150)
    private String direccion;
}
