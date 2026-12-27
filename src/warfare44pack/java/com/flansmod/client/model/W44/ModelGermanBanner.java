package com.flansmod.client.model.W44;

import com.flansmod.client.model.ModelProp;
import com.flansmod.client.tmt.ModelRendererTurbo;

public class ModelGermanBanner extends ModelProp {
   int textureX = 64;
   int textureY = 64;

   public ModelGermanBanner() {
      propModel = new ModelRendererTurbo[3];
      propModel[0] = new ModelRendererTurbo(this, 0, 4, textureX, textureY);
      propModel[1] = new ModelRendererTurbo(this, 1, 1, textureX, textureY);
      propModel[2] = new ModelRendererTurbo(this, 25, 1, textureX, textureY);
      propModel[0].addShapeBox(0.0F, 0.0F, 0.0F, 1, 38, 23, 0.0F, -0.3F, 0.0F, -3.15F, -0.3F, 0.0F, -3.15F, -0.3F, 0.0F, -3.15F, -0.3F, 0.0F, -3.15F, -0.3F, -10.0F, -3.15F, -0.3F, -10.0F, -3.15F, -0.3F, -10.0F, -3.15F, -0.3F, -10.0F, -3.15F);
      propModel[0].setRotationPoint(0.1F, -21.0F, -11.5F);
      propModel[0].rotateAngleZ = 0.01745329F;
      propModel[1].addShapeBox(0.0F, 0.0F, 0.0F, 2, 2, 2, 0.0F, -0.3F, 0.0F, -0.15F, -0.3F, 0.0F, -0.15F, -0.3F, 0.0F, -0.15F, -0.3F, 0.0F, -0.15F, -0.3F, 0.0F, -0.15F, -0.3F, 0.0F, -0.15F, -0.3F, 0.0F, -0.15F, -0.3F, 0.0F, -0.15F);
      propModel[1].setRotationPoint(-1.1F, -21.8F, -7.0F);
      propModel[1].rotateAngleZ = 0.03490659F;
      propModel[2].addShapeBox(0.0F, 0.0F, 0.0F, 2, 2, 2, 0.0F, -0.3F, 0.0F, -0.15F, -0.3F, 0.0F, -0.15F, -0.3F, 0.0F, -0.15F, -0.3F, 0.0F, -0.15F, -0.3F, 0.0F, -0.15F, -0.3F, 0.0F, -0.15F, -0.3F, 0.0F, -0.15F, -0.3F, 0.0F, -0.15F);
      propModel[2].setRotationPoint(-1.1F, -21.8F, 5.0F);
      propModel[2].rotateAngleZ = 0.03490659F;
      flipAll();
   }
}
