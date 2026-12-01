// Detector de dos unos seguidos con reset sincrono activo en bajo, flanco de bajada
// y una entrada llamada CLK que no es el reloj (el reloj se llama "reloj").
module maquina_sincrona (
    input  reloj,
    input  rst_n,
    input  CLK,
    output z
);
    localparam A = 2'd0;
    localparam B = 2'd1;
    localparam C = 2'd2;

    reg [1:0] state;

    always @(negedge reloj) begin
        if (!rst_n)
            state <= A;
        else case (state)
            A: state <= CLK ? B : A;
            B: state <= CLK ? C : A;
            C: state <= CLK ? C : A;
            default: state <= A;
        endcase
    end

    assign z = (state == C);
endmodule
