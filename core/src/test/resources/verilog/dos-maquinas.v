// Dos maquinas en un modulo: un semaforo de tres estados y un detector de dos unos seguidos.
module dos_maquinas (
    input  clk,
    input  reset,
    input  x,
    output rojo,
    output visto
);
    reg [1:0] luz;
    reg [1:0] busca;

    always @(posedge clk or posedge reset) begin
        if (reset)
            luz <= 2'd0;
        else case (luz)
            2'd0:    luz <= 2'd1;
            2'd1:    luz <= 2'd2;
            default: luz <= 2'd0;
        endcase
    end

    always @(posedge clk or posedge reset) begin
        if (reset)
            busca <= 2'd0;
        else case (busca)
            2'd0:    busca <= x ? 2'd1 : 2'd0;
            2'd1:    busca <= x ? 2'd2 : 2'd0;
            default: busca <= x ? 2'd2 : 2'd0;
        endcase
    end

    assign rojo  = (luz == 2'd2);
    assign visto = (busca == 2'd2);
endmodule
